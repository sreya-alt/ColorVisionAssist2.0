package com.buggy.colorvisionassist.utils

import android.content.Context
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

object FileUtils {

    fun loadModelFile(
        context: Context,
        fileName: String
    ): MappedByteBuffer {

        val fileDescriptor = context.assets.openFd(fileName)

        val inputStream = fileDescriptor.createInputStream()

        val fileChannel = inputStream.channel

        return fileChannel.map(
            FileChannel.MapMode.READ_ONLY,
            fileDescriptor.startOffset,
            fileDescriptor.declaredLength
        )
    }
}