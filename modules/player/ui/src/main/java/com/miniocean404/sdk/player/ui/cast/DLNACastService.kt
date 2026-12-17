package com.miniocean404.sdk.player.ui.cast

import org.fourthline.cling.UpnpServiceConfiguration
import org.fourthline.cling.android.AndroidUpnpServiceImpl
import org.fourthline.cling.model.types.ServiceType
import org.fourthline.cling.model.types.UDAServiceType

internal class DLNACastService : AndroidUpnpServiceImpl() {
    override fun createConfiguration(): UpnpServiceConfiguration =
        object : DLNAServiceConfiguration() {
            override fun getExclusiveServiceTypes(): Array<ServiceType> = arrayOf(UDAServiceType("AVTransport", 1))
        }
}
