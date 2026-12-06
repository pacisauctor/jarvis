package com.jarvis.assistant.agent

/** Known navigation labels and explicit spoken affirmations for app-generated confirmation prompts. */
object SensitiveActions {
    const val MANUAL = "Please review and complete that action on your phone."
    private val navigationLabels = setOf("search", "back", "home", "menu", "close", "next page", "previous page",
        "खोजें", "वापस", "मेन्यू",
        "buscar", "atrás", "atras", "inicio", "menú", "cerrar", "página siguiente", "página anterior", "siguiente", "anterior")

    fun canNavigate(label: String, editable: Boolean): Boolean =
        (editable && !needsConfirmation(label)) || label.trim().lowercase() in navigationLabels

    // The buttons that send, call, pay or delete, in English and in Spanish (on a phone set to Spanish the labels are
    // "Enviar", "Llamar", "Eliminar"…). Without the Spanish words the confirmation step would be skipped on such a phone.
    private val SENSITIVE = Regex(
        """^\s*(send|call|dial|post|tweet|publish|share|reply|pay|transfer|place order|buy now|confirm payment|delete|submit|""" +
            """enviar|envía|envia|mandar|manda|llamar|llama|marcar|marca|publicar|publica|compartir|comparte|responder|responde|""" +
            """pagar|paga|transferir|transfiere|realizar pedido|hacer pedido|comprar|compra|confirmar pago|confirmar compra|""" +
            """eliminar|elimina|borrar|borra|suprimir|suprime|enviar mensaje|aceptar pago)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE,
    )
    private val affirmative = setOf("yes", "yeah", "yep", "yup", "sure", "ok", "okay", "confirm", "confirmed",
        "go ahead", "yes go ahead", "yeah go ahead", "do it", "send it", "ok send it", "haan", "han", "ha",
        "theek hai", "thik hai", "kar do", "bhej do", "हाँ", "हां", "ठीक है", "कर दो", "भेज दो", "हां कर दो",
        "sí", "si", "sip", "claro", "claro que sí", "claro que si", "por supuesto", "dale", "vale", "de acuerdo", "adelante",
        "sí adelante", "si adelante", "hazlo", "házlo", "envíalo", "envialo", "mándalo", "mandalo", "llámalo", "llamalo",
        "confirmo", "confirmado", "correcto", "afirmativo", "está bien", "esta bien", "sale", "órale", "orale", "va")

    /** True if tapping a control with this label sends, places or deletes something. */
    fun needsConfirmation(label: String): Boolean = label.isNotBlank() && SENSITIVE.containsMatchIn(label)

    /** True only for a clear yes. Anything unclear, or containing a no, counts as "not confirmed". */
    fun isYes(answer: String?): Boolean {
        return answer?.trim()?.trimStart('¡', '¿')?.trimEnd('.', '!', '?')?.lowercase()?.replace(Regex("\\s+"), " ") in affirmative
    }
}
