package com.openmusic.app.network

import com.openmusic.innertube.network.NetworkClientProvider
import com.openmusic.innertube.network.dns.ResilientDns

/**
 * Package-level typealiases exposing `:innertube` DNS and network infrastructure components
 * directly in the `:app` module namespace for cleaner dependency imports.
 */

/**
 * Typealias for [com.openmusic.innertube.network.dns.ResilientDns].
 */
typealias ResilientDns = ResilientDns

/**
 * Typealias for [com.openmusic.innertube.network.NetworkClientProvider].
 */
typealias NetworkClientProvider = NetworkClientProvider
