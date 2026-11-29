package com.ecohabit.app.data

import com.ecohabit.app.domain.AnalysisError
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Exception -> app error, for cases that are hard to create with a real network. */
class ErrorMappingTest {

    @Test
    fun connectTimeout_isNoConnection() {
        // Messages OkHttp uses on Android and on the JVM when it cannot connect in time
        val android = SocketTimeoutException(
            "failed to connect to /192.168.0.105 (port 8000) from /192.168.0.42 (port 41234) after 10000ms",
        )
        assertEquals(AnalysisError.NoConnection, android.toAnalysisError())
        assertEquals(AnalysisError.NoConnection, SocketTimeoutException("connect timed out").toAnalysisError())
    }

    @Test
    fun readTimeout_isTimeout() {
        assertEquals(AnalysisError.Timeout, SocketTimeoutException("timeout").toAnalysisError())
        assertEquals(AnalysisError.Timeout, SocketTimeoutException("Read timed out").toAnalysisError())
        assertEquals(AnalysisError.Timeout, SocketTimeoutException(null as String?).toAnalysisError())
    }

    @Test
    fun otherNetworkErrors_areNoConnection() {
        assertEquals(AnalysisError.NoConnection, ConnectException("Connection refused").toAnalysisError())
        assertEquals(AnalysisError.NoConnection, UnknownHostException("host").toAnalysisError())
        assertEquals(AnalysisError.NoConnection, IOException("reset").toAnalysisError())
    }

    @Test
    fun parsingErrors_areInvalidResponse_andTheRestUnknown() {
        assertEquals(AnalysisError.InvalidResponse, SerializationException("bad").toAnalysisError())
        assertEquals(AnalysisError.Unknown, IllegalStateException("x").toAnalysisError())
    }
}
