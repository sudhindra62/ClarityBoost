package com.clarityboost.app.data.datastore

import androidx.datastore.core.Serializer
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

object AppConfigSerializer : Serializer<AppConfigProto> {
    override val defaultValue: AppConfigProto = AppConfigProto.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): AppConfigProto {
        try {
            return AppConfigProto.parseFrom(input)
        } catch (exception: InvalidProtocolBufferException) {
            throw androidx.datastore.core.CorruptionException("Cannot read proto.", exception)
        } catch (e: java.io.IOException) {
            return AppConfigProto.getDefaultInstance()
        }
    }

    override suspend fun writeTo(
        t: AppConfigProto,
        output: OutputStream
    ) {
        t.writeTo(output)
    }
}
