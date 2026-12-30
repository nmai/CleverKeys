package tribixbite.cleverkeys.prefs

import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.Test

/** Fork only: a saved QWERTY (Gboard-style, split) entry becomes QWERTY (Gboard-style). */
class RenamedLayoutTest {

    private fun loaded(entry: Any) = LayoutsPreference.SERIALIZER.loadItem(entry) as LayoutsPreference.NamedLayout

    @Test
    fun theOldSplitLayoutLoadsAsTheOneItWasSplitFrom() {
        assertThat(loaded("latn_qwerty_us_gboard_split").name).isEqualTo("latn_qwerty_us_gboard_style")
        val bound = loaded(JSONObject().put("kind", "named").put("name", "latn_qwerty_us_gboard_split").put("theme", "rosepine"))
        assertThat(bound.name).isEqualTo("latn_qwerty_us_gboard_style")
        assertThat(bound.theme).isEqualTo("rosepine")
        assertThat(loaded("latn_qwerty_us").name).isEqualTo("latn_qwerty_us")
    }
}
