package com.triple.browser.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadHelperTest {

    @Test
    fun `no content disposition gives no name`() {
        assertNull(DownloadHelper.extractFileNameFromDisposition(null))
        assertNull(DownloadHelper.extractFileNameFromDisposition("   "))
    }

    @Test
    fun `plain quoted filename is extracted`() {
        assertEquals(
            "report final.pdf",
            DownloadHelper.extractFileNameFromDisposition("attachment; filename=\"report final.pdf\"")
        )
    }

    @Test
    fun `rfc5987 filename is decoded`() {
        assertEquals(
            "naïve file.txt",
            DownloadHelper.extractFileNameFromDisposition(
                "attachment; filename*=UTF-8''na%C3%AFve%20file.txt"
            )
        )
    }

    @Test
    fun `utf8 filename wins over plain fallback`() {
        assertEquals(
            "real.txt",
            DownloadHelper.extractFileNameFromDisposition(
                "attachment; filename=\"fallback.txt\"; filename*=UTF-8''real.txt"
            )
        )
    }
}
