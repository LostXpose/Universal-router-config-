package com.example.core.router.detection

import com.example.core.domain.model.AdapterDescriptor
import com.example.core.domain.model.DetectedRouter
import com.example.core.router.adapters.AppleAirPortAdapter
import com.example.core.router.adapters.AsusAdapter
import com.example.core.router.adapters.DLinkAdapter
import com.example.core.router.adapters.DecoAdapter
import com.example.core.router.adapters.FiberHomeAdapter
import com.example.core.router.adapters.GLInetAdapter
import com.example.core.router.adapters.GenericRouterAdapter
import com.example.core.router.adapters.HuaweiAdapter
import com.example.core.router.adapters.LinksysAdapter
import com.example.core.router.adapters.MercusysAdapter
import com.example.core.router.adapters.MikroTikAdapter
import com.example.core.router.adapters.NetgearAdapter
import com.example.core.router.adapters.NokiaAdapter
import com.example.core.router.adapters.OpenWrtAdapter
import com.example.core.router.adapters.RuijieAdapter
import com.example.core.router.adapters.TOTOLINKAdapter
import com.example.core.router.adapters.TPLinkAdapter
import com.example.core.router.adapters.TendaAdapter
import com.example.core.router.adapters.UniFiAdapter
import com.example.core.router.adapters.XiaomiAdapter
import com.example.core.router.adapters.ZTEAdapter
import com.example.core.router.adapters.ZyxelAdapter
import com.example.core.router.api.RouterAdapter
import com.example.core.router.api.RouterHttpTransport

class RouterAdapterRegistry(
    transport: RouterHttpTransport
) {
    val adapters: List<RouterAdapter> = listOf(
        OpenWrtAdapter(transport),
        MikroTikAdapter(transport),
        UniFiAdapter(transport),
        GLInetAdapter(transport),
        TPLinkAdapter(),
        DecoAdapter(),
        TendaAdapter(),
        DLinkAdapter(),
        AsusAdapter(),
        NetgearAdapter(),
        LinksysAdapter(),
        HuaweiAdapter(),
        XiaomiAdapter(),
        MercusysAdapter(),
        AppleAirPortAdapter(),
        ZyxelAdapter(),
        ZTEAdapter(),
        NokiaAdapter(),
        FiberHomeAdapter(),
        TOTOLINKAdapter(),
        RuijieAdapter(),
        GenericRouterAdapter()
    )

    private val genericAdapter = adapters.last()

    fun selectAdapter(router: DetectedRouter?): RouterAdapter {
        if (router == null) return genericAdapter
        return adapters.firstOrNull { it.descriptor.adapterId == router.adapterId }
            ?: adapters.firstOrNull { it != genericAdapter && it.supportsRouter(router) }
            ?: genericAdapter
    }

    fun getDescriptor(adapterId: String): AdapterDescriptor? =
        adapters.firstOrNull { it.descriptor.adapterId == adapterId }?.descriptor

    fun allDescriptors(): List<AdapterDescriptor> = adapters.map { it.descriptor }
}
