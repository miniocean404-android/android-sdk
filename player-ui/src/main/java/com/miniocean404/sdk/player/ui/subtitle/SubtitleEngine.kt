/*
 *                       Copyright (C) of Avery
 *
 *                              _ooOoo_
 *                             o8888888o
 *                             88" . "88
 *                             (| -_- |)
 *                             O\  =  /O
 *                          ____/`- -'\____
 *                        .'  \\|     |//  `.
 *                       /  \\|||  :  |||//  \
 *                      /  _||||| -:- |||||-  \
 *                      |   | \\\  -  /// |   |
 *                      | \_|  ''\- -/''  |   |
 *                      \  .-\__  `-`  ___/-. /
 *                    ___`. .' /- -.- -\  `. . __
 *                 ."" '<  `.___\_<|>_/___.'  >'"".
 *                | | :  `- \`.;`\ _ /`;.`/ - ` : | |
 *                \  \ `-.   \_ __\ /__ _/   .-` /  /
 *           ======`-.____`-.___\_____/___.-`____.-'======
 *                              `=- -='
 *           ^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^
 *              Buddha bless, there will never be bug!!!
 */

package com.miniocean404.sdk.player.ui.subtitle

import com.miniocean404.sdk.player.KernelPlayer
import com.miniocean404.sdk.player.ui.subtitle.model.Subtitle

internal interface SubtitleEngine {
    fun setSubtitlePath(path: String?)

    fun setSubtitleDelay(milliseconds: Int?)

    fun setPlaySubtitleCacheKey(cacheKey: String?)

    fun getPlaySubtitleCacheKey(): String?

    fun start()

    fun pause()

    fun resume()

    fun stop()

    fun reset()

    fun destroy()

    fun bindToMediaPlayer(mediaPlayer: KernelPlayer?)

    fun setOnSubtitlePreparedListener(listener: OnSubtitlePreparedListener?)

    fun setOnSubtitleChangeListener(listener: OnSubtitleChangeListener?)

    interface OnSubtitlePreparedListener {
        fun onSubtitlePrepared(subtitles: List<Subtitle>?)
    }

    interface OnSubtitleChangeListener {
        fun onSubtitleChanged(subtitle: Subtitle?)
    }
}
