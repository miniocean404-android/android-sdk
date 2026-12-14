# AudioCodecProbe 用此成员读取 Media3 实际选中的系统音频解码器。
-keepclassmembers class androidx.media3.exoplayer.mediacodec.MediaCodecRenderer {
    androidx.media3.exoplayer.mediacodec.MediaCodecInfo getCodecInfo();
}
