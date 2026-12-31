#!/bin/sh
# publish-github.sh — 首次把 kana-app 关联到 GitHub 远端、推送 main 与 tags，并给出（或执行）
# 4 个签名 Secrets 的设置命令。
#
# 本脚本只处理远端关联 / 推送 / Secrets 指引：不跑构建、不修改版本号、不改动源码。
# 退出码：0 全部通过；1 用法错误或前置检查未通过；2 token 无效。

set -u

SCRIPT_DIR=$(cd "$(dirname "$0")" && pwd)
REPO_ROOT=$(cd "$SCRIPT_DIR/.." && pwd)
cd "$REPO_ROOT" || exit 1

CHECK_MODE=0
WITH_SECRETS=0

usage() {
	cat <<'EOF'
用法: scripts/publish-github.sh [--check] [--with-secrets]

环境变量:
  GH_REPO_URL   GitHub 仓库地址，二选一格式：
                  https://github.com/<owner>/<repo>(.git)
                  git@github.com:<owner>/<repo>.git
  GITHUB_TOKEN  具备 repo 权限的 Personal Access Token；脚本不会在输出中回显 token 明文。

两种模式:
  (默认) 正式模式：校验工作区与仓库卫生 → 关联 origin → 推送 main 与 tags →
                  打印（加 --with-secrets 且本机有 gh 时实际执行）4 个签名 Secrets 的设置命令。
  --check  只校验、不改任何状态：不设 remote、不 push、不写 Secret。
                  依次检查 GH_REPO_URL 格式、token 有效性、当前分支、工作区是否干净、
                  git ls-files 是否误入库密钥库 / 密钥配置 / APK。

选项:
  --with-secrets  仅在正式模式下生效：本机存在 gh 时，实际执行 4 条 gh secret set；
                  缺省只打印命令供手动执行。
  -h, --help      显示本帮助。
EOF
}

# ---------- 参数解析 ----------
for arg in "$@"; do
	case "$arg" in
	--check) CHECK_MODE=1 ;;
	--with-secrets) WITH_SECRETS=1 ;;
	-h | --help)
		usage
		exit 0
		;;
	*)
		echo "[错误] 未知参数: $arg" >&2
		usage >&2
		exit 1
		;;
	esac
done

# ---------- 1. GH_REPO_URL ----------
if [ -z "${GH_REPO_URL:-}" ]; then
	echo "[错误] 未设置环境变量 GH_REPO_URL" >&2
	usage >&2
	exit 1
fi

# 从 URL 解析 owner/repo；解析失败返回空串。
parse_repo_slug() {
	url="$1"
	case "$url" in
	https://github.com/*)
		rest=${url#https://github.com/}
		rest=${rest%.git}
		printf '%s' "$rest"
		;;
	git@github.com:*)
		rest=${url#git@github.com:}
		rest=${rest%.git}
		printf '%s' "$rest"
		;;
	*)
		printf ''
		;;
	esac
}

REPO_SLUG=$(parse_repo_slug "$GH_REPO_URL")
case "$REPO_SLUG" in
*/*)
	owner=${REPO_SLUG%/*}
	repo=${REPO_SLUG#*/}
	if [ -z "$owner" ] || [ -z "$repo" ]; then
		REPO_SLUG=""
	fi
	;;
*)
	REPO_SLUG=""
	;;
esac

if [ -z "$REPO_SLUG" ]; then
	echo "[错误] GH_REPO_URL 格式无法识别: $GH_REPO_URL" >&2
	echo "       应为 https://github.com/<owner>/<repo> 或 git@github.com:<owner>/<repo>.git" >&2
	exit 1
fi
echo "[1/5] GH_REPO_URL 格式 OK: $GH_REPO_URL（owner/repo: $REPO_SLUG）"

# ---------- 2. token 校验 ----------
# 未设置 / 为空时，GitHub 同样返回 401 Bad credentials，下面统一按非 200 处理。
HTTP_CODE=$(curl -s -o /tmp/kana-github-user.json -w "%{http_code}" \
	-H "Authorization: Bearer ${GITHUB_TOKEN:-}" \
	-H "Accept: application/vnd.github+json" \
	https://api.github.com/user)

if [ "$HTTP_CODE" != "200" ]; then
	echo "[错误] GitHub token 无效（HTTP $HTTP_CODE）。未回显 token 明文；请检查令牌是否过期、是否具备 repo 权限。" >&2
	exit 2
fi
echo "[2/5] GitHub token 校验 OK（HTTP 200）"

# ---------- 3. 当前分支 ----------
BRANCH=$(git rev-parse --abbrev-ref HEAD)
if [ "$BRANCH" != "main" ]; then
	echo "[错误] 当前分支为「$BRANCH」，预期 main。" >&2
	exit 1
fi
echo "[3/5] 当前分支 OK: $BRANCH"

# ---------- 4. 工作区是否干净 ----------
DIRTY=$(git status --porcelain)
if [ -n "$DIRTY" ]; then
	echo "[错误] 工作区不干净，存在未提交改动：" >&2
	echo "$DIRTY" >&2
	exit 1
fi
echo "[4/5] 工作区干净 OK"

# ---------- 5. 仓库卫生：敏感文件不得入库 ----------
# 匹配 *.jks / *.keystore / *.apk，以及精确的 keystore.properties；
# keystore.properties.example 为模板，不匹配。
TRACKED_SECRETS=$(git ls-files | grep -Ei '(^|/)[^/]*\.(jks|keystore|apk)$|^keystore\.properties$' || true)
if [ -n "$TRACKED_SECRETS" ]; then
	echo "[错误] 以下敏感文件疑似入库，禁止发布：" >&2
	echo "$TRACKED_SECRETS" >&2
	exit 1
fi
echo "[5/5] 仓库卫生 OK：未追踪到密钥库 / 密钥配置 / APK"

# ---------- --check 模式：到此为止，不改状态 ----------
if [ "$CHECK_MODE" = "1" ]; then
	echo "--check 模式：全部检查通过，未设置 remote、未 push、未写任何 Secret。"
	exit 0
fi

# ================= 正式模式（以下会改动远端状态） =================

# ---------- 关联 origin ----------
if git remote get-url origin >/dev/null 2>&1; then
	git remote set-url origin "$GH_REPO_URL" || {
		echo "[错误] git remote set-url origin 失败" >&2
		exit 1
	}
else
	git remote add origin "$GH_REPO_URL" || {
		echo "[错误] git remote add origin 失败" >&2
		exit 1
	}
fi
echo "[远端] origin 已配置: $GH_REPO_URL"

# ---------- 推送 main 与 tags ----------
git push -u origin main --tags || {
	echo "[错误] git push 失败：请确认远端仓库已存在、token 具备推送权限。" >&2
	exit 1
}
echo "[推送] main 与 tags 已推送至 origin"

# ---------- 读取本地签名配置 ----------
PROPS=keystore.properties
if [ ! -f "$PROPS" ]; then
	echo "[警告] 未找到 $PROPS，无法读取本地签名口令；请按下方说明手动配置 4 个 Secrets。"
	PROPS_MISSING=1
else
	PROPS_MISSING=0
	getprop() {
		grep -E "^$1=" "$PROPS" | head -1 | cut -d= -f2- | sed 's/[[:space:]]*$//'
	}
	STORE_FILE=$(getprop storeFile)
	STORE_PASS=$(getprop storePassword)
	KEY_ALIAS=$(getprop keyAlias)
	KEY_PASS=$(getprop keyPassword)
fi

echo
echo "=== 配置 GitHub Secrets（仓库: $REPO_SLUG）==="
echo "对应关系：KANA_RELEASE_KEYSTORE ← $PROPS 的 storeFile（jks 的 base64）；"
echo "          KANA_STORE_PASSWORD ← storePassword；KANA_KEY_ALIAS ← keyAlias；KANA_KEY_PASSWORD ← keyPassword。"

if [ "$PROPS_MISSING" -eq 0 ]; then
	cat <<EOF
1) KANA_RELEASE_KEYSTORE（密钥库 base64）:
   cat $STORE_FILE | base64 -w0 | gh secret set KANA_RELEASE_KEYSTORE --repo $REPO_SLUG
2) KANA_STORE_PASSWORD（值取自 $PROPS 的 storePassword；不在命令行回显明文）:
   printf '%s' "\$STORE_PASS" | gh secret set KANA_STORE_PASSWORD --repo $REPO_SLUG
3) KANA_KEY_ALIAS（值取自 $PROPS 的 keyAlias）:
   printf '%s' "\$KEY_ALIAS" | gh secret set KANA_KEY_ALIAS --repo $REPO_SLUG
4) KANA_KEY_PASSWORD（值取自 $PROPS 的 keyPassword；不在命令行回显明文）:
   printf '%s' "\$KEY_PASS" | gh secret set KANA_KEY_PASSWORD --repo $REPO_SLUG
EOF
else
	cat <<'EOF'
1) KANA_RELEASE_KEYSTORE: 本地 jks 文件的 base64（base64 -w0 release.jks）
2) KANA_STORE_PASSWORD:   密钥库口令
3) KANA_KEY_ALIAS:        密钥别名
4) KANA_KEY_PASSWORD:     密钥口令
EOF
fi

# ---------- 可选：实际写入 Secrets ----------
if [ "$WITH_SECRETS" = "1" ]; then
	if ! command -v gh >/dev/null 2>&1; then
		echo "提示: 本机未安装 gh，已跳过 Secrets 写入；请手动执行上面的命令。"
	elif [ "$PROPS_MISSING" -eq 1 ]; then
		echo "提示: 缺少 $PROPS，已跳过 Secrets 写入；请补齐后手动执行。"
	else
		echo "--- 使用 gh 写入 Secrets ---"
		base64 -w0 "$STORE_FILE" | gh secret set KANA_RELEASE_KEYSTORE --repo "$REPO_SLUG" || {
			echo "[错误] 写入 KANA_RELEASE_KEYSTORE 失败" >&2
			exit 1
		}
		printf '%s' "$STORE_PASS" | gh secret set KANA_STORE_PASSWORD --repo "$REPO_SLUG" || {
			echo "[错误] 写入 KANA_STORE_PASSWORD 失败" >&2
			exit 1
		}
		printf '%s' "$KEY_ALIAS" | gh secret set KANA_KEY_ALIAS --repo "$REPO_SLUG" || {
			echo "[错误] 写入 KANA_KEY_ALIAS 失败" >&2
			exit 1
		}
		printf '%s' "$KEY_PASS" | gh secret set KANA_KEY_PASSWORD --repo "$REPO_SLUG" || {
			echo "[错误] 写入 KANA_KEY_PASSWORD 失败" >&2
			exit 1
		}
		echo "Secrets 写入完成。"
	fi
else
	echo "提示: 未加 --with-secrets，已仅打印命令；在登录 gh 的本机加 --with-secrets 可实际执行上述写入。"
fi
