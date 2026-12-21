package com.proj.hslnav.core.network.catalog

interface ModeCatalogRemoteSource {
    suspend fun getModeCatalog(mode: NetworkCatalogMode): NetworkModeCatalog
}
