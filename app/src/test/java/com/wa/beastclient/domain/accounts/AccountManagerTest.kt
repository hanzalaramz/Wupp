package com.wa.beastclient.domain.accounts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountManagerTest {

    @Test
    fun `sanitizeAccountId normalizes invalid chars and defaults blanks`() {
        assertEquals(AccountManager.DEFAULT_ACCOUNT_ID, sanitizeAccountId(""))
        assertEquals(AccountManager.DEFAULT_ACCOUNT_ID, sanitizeAccountId("   "))
        assertEquals("acc_2", sanitizeAccountId("acc_2"))
        assertEquals("work_phone-1", sanitizeAccountId(" Work Phone-1 "))
        assertEquals("user_dot_net", sanitizeAccountId("user.dot@net"))
    }

    @Test
    fun `scopedPrefsName preserves legacy root names for default account`() {
        assertEquals("wupp_stealth_matrix", scopedPrefsName("wupp_stealth_matrix", AccountManager.DEFAULT_ACCOUNT_ID))
        assertEquals("wupp_stealth_matrix", scopedPrefsName("wupp_stealth_matrix", "   "))
        assertEquals("wupp_stealth_matrix__acct_acc_2", scopedPrefsName("wupp_stealth_matrix", "acc_2"))
        assertEquals("wupp_jid_aliases__acct_work_1", scopedPrefsName("wupp_jid_aliases", "Work/1"))
    }

    @Test
    fun `wuppAccount formats displayPhone and displayTitle cleanly`() {
        val full = WuppAccount(
            id = "acc_2",
            label = "Work",
            ownJid = "15551234567:42@s.whatsapp.net",
            pushName = "Alice"
        )
        assertEquals("+15551234567", full.displayPhone)
        assertEquals("Work", full.displayTitle)

        val fallbackTitle = WuppAccount(
            id = "acc_3",
            label = "",
            ownJid = "447700900123@s.whatsapp.net",
            pushName = ""
        )
        assertEquals("+447700900123", fallbackTitle.displayPhone)
        assertEquals("+447700900123", fallbackTitle.displayTitle)

        val unlinked = WuppAccount(id = "acc_4", label = "", ownJid = "", pushName = "")
        assertEquals("", unlinked.displayPhone)
        assertEquals("Account", unlinked.displayTitle)
    }

    @Test
    fun `isSameWhatsAppAccount ignores companion device slots and distinguishes different numbers`() {
        assertTrue(
            isSameWhatsAppAccount(
                sourceJid = "923001234567:5@s.whatsapp.net",
                sourceLid = "",
                linkedJid = "923001234567:14@s.whatsapp.net",
                linkedLid = "273517488016967@lid"
            )
        )
        assertFalse(
            isSameWhatsAppAccount(
                sourceJid = "923001234567:5@s.whatsapp.net",
                sourceLid = "273517488016967@lid",
                linkedJid = "923119876543:14@s.whatsapp.net",
                linkedLid = "111222333444555@lid"
            )
        )
        assertTrue(
            isSameWhatsAppAccount(
                sourceJid = "273517488016967:2@lid",
                sourceLid = "273517488016967@lid",
                linkedJid = "273517488016967:9@lid",
                linkedLid = "273517488016967@lid"
            )
        )
        assertFalse(
            isSameWhatsAppAccount(
                sourceJid = "273517488016967@lid",
                sourceLid = "",
                linkedJid = "999888777666555@lid",
                linkedLid = ""
            )
        )
    }

    @Test
    fun `resolveViewOnceLinkOutcome separates same account, new different account, and existing other account`() {
        val accounts = listOf(
            WuppAccount(id = "default", label = "Primary", ownJid = "923001234567@s.whatsapp.net"),
            WuppAccount(id = "acc_3", label = "Work", ownJid = "447700900123@s.whatsapp.net")
        )

        val same = resolveViewOnceLinkOutcome(
            sourceAccountId = "default",
            sourceOwnJid = "923001234567:4@s.whatsapp.net",
            sourceOwnLid = "",
            linkedOwnJid = "923001234567:11@s.whatsapp.net",
            linkedOwnLid = "273517488016967@lid",
            stagingAccountId = "acc_2",
            existingAccounts = accounts
        )
        assertEquals(ViewOnceLinkResolution.SameAccount("default"), same)

        val brandNewDifferent = resolveViewOnceLinkOutcome(
            sourceAccountId = "default",
            sourceOwnJid = "923001234567@s.whatsapp.net",
            sourceOwnLid = "",
            linkedOwnJid = "15559990000:7@s.whatsapp.net",
            linkedOwnLid = "",
            stagingAccountId = "acc_2",
            existingAccounts = accounts
        )
        assertEquals(ViewOnceLinkResolution.NewDifferentAccount("acc_2"), brandNewDifferent)

        val existingOther = resolveViewOnceLinkOutcome(
            sourceAccountId = "default",
            sourceOwnJid = "923001234567@s.whatsapp.net",
            sourceOwnLid = "",
            linkedOwnJid = "447700900123:8@s.whatsapp.net",
            linkedOwnLid = "",
            stagingAccountId = "acc_2",
            existingAccounts = accounts
        )
        assertEquals(ViewOnceLinkResolution.ExistingOtherAccount("acc_3"), existingOther)
    }
}
