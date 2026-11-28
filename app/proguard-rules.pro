# R8 规则。开启 isMinifyEnabled 后生效。
#
# Media3 的不少组件是按类名反射创建的（DefaultMediaSourceFactory 找 HLS / DASH / RTSP
# 的 Factory，DefaultRenderersFactory 找扩展解码器）。media3-exoplayer 自带 consumer
# 规则覆盖了主要几项，这里把播放链路实际用到的再显式保一遍 —— 少一条的后果是
# 「有的电台能播、HLS 的全哑了」，而且只在 release 包里出现，很难查。
-keepclasseswithmembers class androidx.media3.exoplayer.hls.HlsMediaSource$Factory {
    <init>(androidx.media3.datasource.DataSource$Factory);
}
-keepclasseswithmembers class androidx.media3.exoplayer.dash.DashMediaSource$Factory {
    <init>(androidx.media3.datasource.DataSource$Factory);
}
-keepclasseswithmembers class androidx.media3.exoplayer.rtsp.RtspMediaSource$Factory {
    <init>();
}

# MediaSession 会被系统媒体组件跨进程调用，类名和方法签名要留着
-keep class androidx.media3.session.MediaSession { *; }
-keep class androidx.media3.session.MediaSession$Callback { *; }

# 排序拖拽的手势实现是挂在 LazyColumn 上的 suspend 扩展函数。R8 会把它整个当成
# 「没被引用」删掉（调用点在 Compose 的 pointerInput lambda 里，走的是
# 协程状态机，可达性分析有时摸不到），release 包里表现就是「长按没反应」。
# 显式留下来，代价是几 KB。
-keep class com.radio.simple.ui.DragGestureKt { *; }
-keep class com.radio.simple.ui.ReorderKt { *; }
-keepclassmembers class com.radio.simple.ui.DragGestureKt {
    public static java.lang.Object detectLongPressDrag(...);
}
