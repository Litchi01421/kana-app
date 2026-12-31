# ---- v0.8.0 商业版 R8 / ProGuard 规则 ----
# Compose、Material3、AndroidX 的 keep 规则已由各自 AAR 的 consumer-rules.pro 提供，
# 这里只保留本项目自己的数据/内容模型（反射序列化与枚举名会用在事件 payload 中）。

-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

-keep class com.kana.app.core.** { *; }
-keep enum com.kana.app.core.** { *; }

-dontwarn org.json.**