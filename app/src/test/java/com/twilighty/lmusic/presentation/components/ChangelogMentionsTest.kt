package com.twilighty.lmusic.presentation.components

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class ChangelogMentionsTest {

    @Test
    fun `a bullet without mentions is one plain part`() {
        val parts = splitChangelogMentions("Songs that can't play are skipped.")

        assertThat(parts).containsExactly(ChangelogTextPart("Songs that can't play are skipped."))
    }

    @Test
    fun `a mention in the middle splits the bullet into three parts in order`() {
        val parts = splitChangelogMentions("Thanks to @some_user for the fix.")

        assertThat(parts).containsExactly(
            ChangelogTextPart("Thanks to "),
            ChangelogTextPart("@some_user", mentionUsername = "some_user"),
            ChangelogTextPart(" for the fix.")
        ).inOrder()
    }

    @Test
    fun `mentions at the start and the end leave no empty parts`() {
        val parts = splitChangelogMentions("@first and @second")

        assertThat(parts).containsExactly(
            ChangelogTextPart("@first", mentionUsername = "first"),
            ChangelogTextPart(" and "),
            ChangelogTextPart("@second", mentionUsername = "second")
        ).inOrder()
    }

    @Test
    fun `the parts always join back into the original bullet`() {
        val bullets = listOf(
            "",
            "@",
            "a@b @c, @d-e",
            "Faster flip-to-pause, snappier vibration and 120 Hz support."
        )

        bullets.forEach { bullet ->
            assertThat(splitChangelogMentions(bullet).joinToString("") { it.text }).isEqualTo(bullet)
        }
    }

    @Test
    fun `a lone at sign is plain text`() {
        assertThat(splitChangelogMentions("mail @ home")).containsExactly(ChangelogTextPart("mail @ home"))
    }
}
