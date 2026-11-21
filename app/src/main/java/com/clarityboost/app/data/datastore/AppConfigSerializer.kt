package com.clarityboost.app.data.datastore

import androidx.datastore.core.Serializer
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

object AppConfigSerializer : Serializer<AppConfigProto> {
    override val defaultValue: AppConfigProto = AppConfigProto.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): AppConfigProto {
        return try {
            AppConfigProto.parseFrom(input)
        } catch (e: Exception) {
            AppConfigProto.getDefaultInstance()
        }
    }

    override suspend fun writeTo(
        t: AppConfigProto,
        output: OutputStream
    ) {
        t.writeTo(output)
    }
}
