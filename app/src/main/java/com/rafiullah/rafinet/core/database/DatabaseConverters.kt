package com.rafiullah.rafinet.core.database

import androidx.room.TypeConverter
import com.rafiullah.rafinet.core.model.AuthType
import com.rafiullah.rafinet.core.model.TunnelProtocol

class DatabaseConverters {

    @TypeConverter
    fun fromAuthType(value: AuthType): String = value.name

    @TypeConverter
    fun toAuthType(value: String): AuthType {
        return try {
            AuthType.valueOf(value)
        } catch (_: Exception) {
            AuthType.PASSWORD
        }
    }

    @TypeConverter
    fun fromTunnelProtocol(value: TunnelProtocol): String = value.name

    @TypeConverter
    fun toTunnelProtocol(value: String): TunnelProtocol {
        return try {
            TunnelProtocol.valueOf(value)
        } catch (_: Exception) {
            TunnelProtocol.SSH_TLS
        }
    }
}
