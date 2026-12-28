package com.rafiullah.rafinet.core.tunnel.v2ray

import com.rafiullah.rafinet.core.model.ServerProfile
import org.json.JSONArray
import org.json.JSONObject

/**
 * Generates standard Xray / V2Ray-core JSON configuration from a RafiNet [ServerProfile].
 * Supports VMess, VLESS (TLS / Reality / Vision), Trojan, and Shadowsocks.
 */
object V2RayConfigGenerator {

    fun generateClientConfig(
        profile: ServerProfile,
        socksPort: Int = 10808,
        dnsServer: String = "1.1.1.1"
    ): String {
        val root = JSONObject()

        root.put("log", JSONObject().apply {
            put("loglevel", "warning")
        })

        // Local SOCKS5 inbound (consumed by hev-socks5-tunnel)
        root.put("inbounds", JSONArray().apply {
            put(JSONObject().apply {
                put("tag", "socks-in")
                put("listen", "127.0.0.1")
                put("port", socksPort)
                put("protocol", "socks")
                put("settings", JSONObject().apply {
                    put("auth", "noauth")
                    put("udp", true)
                })
                put("sniffing", JSONObject().apply {
                    put("enabled", true)
                    put("destOverride", JSONArray().apply {
                        put("http")
                        put("tls")
                    })
                })
            })
        })

        val outbound = when (profile.v2rayType.uppercase()) {
            "VLESS" -> buildVlessOutbound(profile)
            "TROJAN" -> buildTrojanOutbound(profile)
            "SHADOWSOCKS", "SS" -> buildShadowsocksOutbound(profile)
            else -> buildVmessOutbound(profile)
        }
        outbound.put("streamSettings", buildStreamSettings(profile))

        root.put("outbounds", JSONArray().apply {
            put(outbound)
            put(JSONObject().apply {
                put("tag", "direct")
                put("protocol", "freedom")
            })
            put(JSONObject().apply {
                put("tag", "block")
                put("protocol", "blackhole")
            })
        })

        root.put("dns", JSONObject().apply {
            put("servers", JSONArray().apply {
                put(dnsServer.ifBlank { "1.1.1.1" })
            })
        })

        return root.toString(2)
    }

    private fun buildVmessOutbound(profile: ServerProfile): JSONObject {
        return JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "vmess")
            put("settings", JSONObject().apply {
                put("vnext", JSONArray().apply {
                    put(JSONObject().apply {
                        put("address", profile.host)
                        put("port", profile.port)
                        put("users", JSONArray().apply {
                            put(JSONObject().apply {
                                put("id", profile.v2rayUuid.orEmpty())
                                put("alterId", profile.v2rayAlterId)
                                put("security", profile.v2raySecurity.ifBlank { "auto" })
                            })
                        })
                    })
                })
            })
        }
    }

    private fun buildVlessOutbound(profile: ServerProfile): JSONObject {
        val userObj = JSONObject().apply {
            put("id", profile.v2rayUuid.orEmpty())
            put("encryption", "none")
            if (profile.v2rayFlow.isNotBlank()) {
                put("flow", profile.v2rayFlow)
            }
        }
        return JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "vless")
            put("settings", JSONObject().apply {
                put("vnext", JSONArray().apply {
                    put(JSONObject().apply {
                        put("address", profile.host)
                        put("port", profile.port)
                        put("users", JSONArray().apply { put(userObj) })
                    })
                })
            })
        }
    }

    private fun buildTrojanOutbound(profile: ServerProfile): JSONObject {
        return JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "trojan")
            put("settings", JSONObject().apply {
                put("servers", JSONArray().apply {
                    put(JSONObject().apply {
                        put("address", profile.host)
                        put("port", profile.port)
                        put("password", profile.v2rayUuid ?: profile.password.orEmpty())
                    })
                })
            })
        }
    }

    private fun buildShadowsocksOutbound(profile: ServerProfile): JSONObject {
        return JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "shadowsocks")
            put("settings", JSONObject().apply {
                put("servers", JSONArray().apply {
                    put(JSONObject().apply {
                        put("address", profile.host)
                        put("port", profile.port)
                        put("method", profile.v2rayMethod.ifBlank { "aes-256-gcm" })
                        put("password", profile.v2rayUuid ?: profile.password.orEmpty())
                    })
                })
            })
        }
    }

    private fun buildStreamSettings(profile: ServerProfile): JSONObject {
        val network = profile.v2rayNetwork.lowercase().ifBlank { "tcp" }
        val stream = JSONObject().apply {
            put("network", network)
        }

        val sni = profile.sni.ifBlank { profile.v2rayHostHeader.ifBlank { profile.host } }
        when {
            profile.v2rayReality -> {
                stream.put("security", "reality")
                stream.put("realitySettings", JSONObject().apply {
                    put("serverName", sni)
                    put("fingerprint", profile.v2rayFingerprint.ifBlank { "chrome" })
                    put("publicKey", profile.v2rayPublicKey)
                    put("shortId", profile.v2rayShortId)
                })
            }
            profile.v2rayTls || profile.tlsEnabled -> {
                stream.put("security", "tls")
                stream.put("tlsSettings", JSONObject().apply {
                    put("serverName", sni)
                    put("allowInsecure", false)
                    if (profile.v2rayFingerprint.isNotBlank()) {
                        put("fingerprint", profile.v2rayFingerprint)
                    }
                    if (profile.alpn.isNotBlank()) {
                        put("alpn", JSONArray().apply {
                            profile.alpn.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { put(it) }
                        })
                    }
                })
            }
            else -> {
                stream.put("security", "none")
            }
        }

        when (network) {
            "ws" -> {
                stream.put("wsSettings", JSONObject().apply {
                    put("path", profile.v2rayWsPath.ifBlank { "/" })
                    if (profile.v2rayHostHeader.isNotBlank()) {
                        put("headers", JSONObject().apply {
                            put("Host", profile.v2rayHostHeader)
                        })
                    }
                })
            }
            "grpc" -> {
                stream.put("grpcSettings", JSONObject().apply {
                    put("serviceName", profile.v2rayWsPath)
                })
            }
            "http", "h2" -> {
                stream.put("httpSettings", JSONObject().apply {
                    put("path", profile.v2rayWsPath.ifBlank { "/" })
                    if (profile.v2rayHostHeader.isNotBlank()) {
                        put("host", JSONArray().apply {
                            put(profile.v2rayHostHeader)
                        })
                    }
                })
            }
        }

        return stream
    }
}
