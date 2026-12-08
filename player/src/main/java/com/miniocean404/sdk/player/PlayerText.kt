package com.miniocean404.sdk.player

import android.content.Context

public object PlayerText {
    public fun interface Localizer {
        public fun localizedString(
            context: Context,
            resId: Int,
            args: Array<out Any?>,
        ): String
    }

    @Volatile
    public var localizer: Localizer = Localizer { context, resId, args -> context.getString(resId, *args) }

    public fun get(
        context: Context,
        resId: Int,
        vararg args: Any?,
    ): String = localizer.localizedString(context, resId, args)
}
