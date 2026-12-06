package com.jarvis.assistant.accessibility

/**
 * What Jarvis never reads off the screen. Screen text goes to the AI model the user chose, often a cloud one, so:
 * - apps that hold money, passwords or sign-in codes are not read at all (the window is reported as private, which also
 *   blocks screenshots of it), and Jarvis cannot be steered inside them;
 * - in every other app, card-like numbers and sign-in codes are masked before the text leaves the phone.
 * Most apps never mark their own views as sensitive, so this cannot rely on the apps. Pure logic, unit-tested.
 */
object PrivateScreens {
    /** Exact packages: authenticators, password managers and wallets whose names give no hint. */
    private val PACKAGES = setOf(
        "com.google.android.apps.authenticator2", "com.azure.authenticator", "com.authy.authy",
        "org.fedorahosted.freeotp", "org.liberty.android.freeotpplus", "com.beemdevelopment.aegis",
        "com.duosecurity.duomobile", "com.okta.android.auth", "com.lastpass.authenticator",
        "com.x8bit.bitwarden", "com.lastpass.lpandroid", "com.agilebits.onepassword", "com.onepassword.android",
        "com.dashlane", "com.callpod.android_apps.keeper", "keepass2android.keepass2android",
        "keepass2android.keepass2android_nonet", "com.kunzisoft.keepass.free", "com.kunzisoft.keepass.libre",
        "com.google.android.apps.walletnfcrel", "com.samsung.android.spay", "com.samsung.android.samsungpass",
        "com.paypal.android.p2pmobile", "com.venmo", "com.squareup.cash", "com.revolut.revolut",
        "com.transferwise.android", "com.mercadopago.wallet", "com.nu.production", "com.binance.dev",
        "com.coinbase.android", "io.metamask", "com.wallet.crypto.trustapp",
        "com.phonepe.app", "net.one97.paytm", "com.google.android.apps.nbu.paisa.user",
    )

    /**
     * Words that, as part of a package name, mark a bank or a payment app (com.bbva.bbvacontigo, mx.com.bancomer…).
     * Matched against the dot-separated parts of the name, so "bank" does not match a word that merely contains it.
     */
    private val WORDS = setOf(
        "bank", "banking", "banco", "banca", "bancomer", "banorte", "banamex", "citibanamex", "bbva", "santander",
        "scotiabank", "hsbc", "inbursa", "azteca", "bancoppel", "nubank", "itau", "bradesco", "galicia", "bancolombia",
        "davivienda", "chase", "wellsfargo", "citi", "barclays", "monzo", "wallet", "authenticator", "authy", "otp",
        "2fa", "keepass", "bitwarden", "passwordmanager", "vault",
    )

    /** Part endings and beginnings that mark a bank inside a longer part ("mibanco", "bankingapp", "bancamovil"). */
    private val PART_HINTS = listOf("bank", "banco", "banca", "banking")

    /** True if Jarvis should not read or act inside the app [packageName]. */
    fun isPrivateApp(packageName: String?): Boolean {
        val pkg = packageName?.lowercase() ?: return false
        if (pkg in PACKAGES) return true
        return pkg.split('.', '_').any { part ->
            part in WORDS || PART_HINTS.any { h -> part.length > h.length && (part.endsWith(h) || part.startsWith(h)) }
        }
    }

    // ---- masking ----

    /** 12 or more digits, possibly in groups: card, account and ID numbers. */
    // Not after "+": an international phone number ("+52 55 1234 5678") is not a card number.
    private val LONG_NUMBER = Regex("""(?<![\d+])(?:\d[ -]?){11,}\d(?!\d)""")

    /** A word that says the number next to it is a sign-in code. */
    private val CODE_WORD = Regex(
        """(?i)\b(code|codes|otp|passcode|pin|verification|verify|one[- ]time|2fa|token|código|codigo|clave|contraseña|""" +
            """contrasena|verificación|verificacion|verifica|autenticación|autenticacion|nip|token)\b""",
    )
    private val SHORT_CODE = Regex("""(?<![\d.,:/-])\d{4,8}(?![\d.,:/-])""")

    /**
     * [text] with card-like numbers reduced to their last four digits ("•••• 1234"), and, when the text talks about a
     * code, 4- to 8-digit numbers replaced by "••••". Prices, times and dates are left as they are.
     */
    fun mask(text: String): String {
        var out = LONG_NUMBER.replace(text) { m ->
            val digits = m.value.filter(Char::isDigit)
            "•••• " + digits.takeLast(4)
        }
        if (CODE_WORD.containsMatchIn(out)) out = SHORT_CODE.replace(out, "••••")
        return out
    }
}
