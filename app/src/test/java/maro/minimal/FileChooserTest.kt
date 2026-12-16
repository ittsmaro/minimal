package maro.minimal

import maro.minimal.browser.FileChooser
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pages send extensions as often as mime types; both have to reach the picker correctly. */
class FileChooserTest {

    @Test
    fun extensionsBecomeMimeTypes() {
        assertEquals("application/pdf", FileChooser.mimeFor(".pdf"))
        assertEquals("image/jpeg", FileChooser.mimeFor("JPG"))
        assertEquals("image/*", FileChooser.mimeFor("image/*"))
        assertEquals("*/*", FileChooser.mimeFor(""))
        assertEquals("*/*", FileChooser.mimeFor(".unknown"))
        assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document", FileChooser.mimeFor(".docx"))
    }
}
