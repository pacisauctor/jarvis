package com.jarvis.assistant.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateScreensTest {
    @Test fun banksWalletsAndAuthenticatorsArePrivate() {
        for (pkg in listOf(
            "com.bbva.bbvacontigo", "mx.com.bancomer.mbanking", "com.santander.app", "com.banorte.movil",
            "com.citibanamex.banamexmobile", "com.mibanco.app", "com.google.android.apps.authenticator2",
            "com.x8bit.bitwarden", "com.google.android.apps.walletnfcrel", "com.paypal.android.p2pmobile",
            "com.mercadopago.wallet", "com.phonepe.app", "com.chase.sig.android",
        )) assertTrue(pkg, PrivateScreens.isPrivateApp(pkg))
    }

    @Test fun everydayAppsAreNot() {
        for (pkg in listOf(
            "com.whatsapp", "com.google.android.youtube", "com.android.chrome", "com.spotify.music",
            "com.google.android.apps.maps", "com.instagram.android", "com.android.settings", "com.google.android.keep",
        )) assertFalse(pkg, PrivateScreens.isPrivateApp(pkg))
        assertFalse(PrivateScreens.isPrivateApp(null))
    }

    @Test fun cardNumbersKeepOnlyTheLastFourDigits() {
        assertEquals("Card •••• 4242", PrivateScreens.mask("Card 4242 4242 4242 4242"))
        assertEquals("Cuenta •••• 7890", PrivateScreens.mask("Cuenta 0123456789017890"))
    }

    @Test fun codesAreMaskedOnlyWhenTheTextTalksAboutACode() {
        assertEquals("Your verification code is ••••", PrivateScreens.mask("Your verification code is 482913"))
        assertEquals("Tu código de WhatsApp: •••• No lo compartas.", PrivateScreens.mask("Tu código de WhatsApp: 123456 No lo compartas."))
        // Ordinary numbers stay: prices, times, dates, years, phone extensions in plain text.
        assertEquals("Total $1,250.00 at 18:30 on 2026-12-06", PrivateScreens.mask("Total $1,250.00 at 18:30 on 2026-12-06"))
        assertEquals("Llegamos en 2026", PrivateScreens.mask("Llegamos en 2026"))
    }
}
