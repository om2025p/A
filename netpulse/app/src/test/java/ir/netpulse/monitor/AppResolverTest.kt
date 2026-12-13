package ir.netpulse.monitor

import android.content.Context
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import ir.netpulse.monitor.data.AppResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AppResolverTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val resolver = AppResolver(context)

    @Test
    fun `system uid gets a readable name`() {
        assertEquals("سیستم اندروید", AppResolver.labelForUid(1000))
        assertEquals("سرور رسانه", AppResolver.labelForUid(1013))
    }

    @Test
    fun `unknown uid is labelled not shown as raw uid only`() {
        assertEquals("برنامه ناشناس (uid:99999)", AppResolver.labelForUid(99999))
    }

    @Test
    fun `own uid resolves to a readable label`() {
        val resolved = resolver.resolveUid(Process.myUid())
        assertTrue(resolved.label.isNotBlank())
        assertTrue(
            "باید یا نام بسته باشد یا برچسب خوانا، نه رشته خالی",
            resolved.packageName == context.packageName || resolved.packageName.startsWith("uid:"),
        )
    }

    @Test
    fun `legacy uid rows are repaired on read`() {
        assertEquals("سیستم اندروید", resolver.displayLabel("uid:1000", "uid:1000"))
        assertTrue(!resolver.displayLabel(context.packageName, context.packageName).startsWith("uid:"))
    }

    @Test
    fun `real label is kept when present`() {
        assertEquals("تلگرام", resolver.displayLabel("org.telegram.messenger", "تلگرام"))
        assertTrue(resolver.displayLabel("org.unknown.app", "org.unknown.app").isNotBlank())
    }
}
