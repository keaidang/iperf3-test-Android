package com.keaidang.iperf3

import com.keaidang.iperf3.engine.SpeedTestEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTestEngineTest {
    @Test
    fun parseBandwidth_handlesAllUnitsIncludingBareBits() {
        assertEquals(0f, SpeedTestEngine.parseBandwidth("[  5]   0.00-1.00   sec  0.00 Bytes  0.00 bits/sec")!!, 0.0001f)
        assertEquals(0.0005f, SpeedTestEngine.parseBandwidth("[  5]   0.00-1.00   sec  62.5 Bytes  500 bits/sec")!!, 0.00001f)
        assertEquals(0.512f, SpeedTestEngine.parseBandwidth("[  5]   0.00-1.00   sec  64.0 KBytes  512 Kbits/sec")!!, 0.0001f)
        assertEquals(95.7f, SpeedTestEngine.parseBandwidth("[  5]   0.00-1.00   sec  11.4 MBytes  95.7 Mbits/sec")!!, 0.001f)
        assertEquals(1250f, SpeedTestEngine.parseBandwidth("[  5]   0.00-1.00   sec  149 MBytes  1.25 Gbits/sec")!!, 0.01f)
        assertEquals(1_500_000f, SpeedTestEngine.parseBandwidth("[  5]   0.00-1.00   sec  179 GBytes  1.5 Tbits/sec")!!, 1f)
    }

    @Test
    fun parseBandwidth_handlesSumLineAndNonBandwidthLines() {
        assertEquals(191f, SpeedTestEngine.parseBandwidth("[SUM]   0.00-1.00   sec  22.8 MBytes  191 Mbits/sec")!!, 0.001f)
        assertNull(SpeedTestEngine.parseBandwidth("Connecting to host 192.168.1.1, port 5201"))
        assertNull(SpeedTestEngine.parseBandwidth("iperf3: error - unable to connect to server: Connection refused"))
    }

    @Test
    fun historySampleCaps_coverFullMaxClientDurationAndServerSessions() {
        assertTrue(SpeedTestEngine.MAX_CLIENT_HISTORY_SAMPLES >= 120)
        assertTrue(SpeedTestEngine.MAX_SERVER_HISTORY_SAMPLES >= 600)
    }
}
