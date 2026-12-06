package com.jarvis.assistant.agent

/** Known navigation labels and explicit spoken affirmations for app-generated confirmation prompts. */
object SensitiveActions {
    const val MANUAL = "Please review and complete that action on your phone."
    private val navigationLabels = setOf("search", "back", "home", "menu", "close", "next page", "previous page",
        "खोजें", "वापस", "मेन्यू",
        // Spanish. Only labels that cannot finish a form: a bare "Siguiente"/"Continuar" is the step button of checkout
        // and sign-up flows, so it is left for the person to tap, like "next" in English.
        "buscar", "atrás", "atras", "menú", "cerrar", "página siguiente", "página anterior")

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
        // Spanish. Only clear answers: short words that are also common in other sentences ("si" = "if", "va", "sale",
        // "vale") could be heard from a TV or a bystander and confirm a call.
        "sí", "claro", "claro que sí", "claro que si", "por supuesto", "de acuerdo", "adelante",
        "sí adelante", "si adelante", "sí hazlo", "si hazlo", "hazlo", "envíalo", "envialo", "mándalo", "mandalo",
        "llámalo", "llamalo", "llámala", "llamala", "sí llama", "si llama", "sí ábrela", "si abrela",
        "confirmo", "confirmado", "afirmativo", "está bien", "esta bien")

    /** True if tapping a control with this label sends, places or deletes something. */
    fun needsConfirmation(label: String): Boolean = label.isNotBlank() && SENSITIVE.containsMatchIn(label)

    /** True only for a clear yes. Anything unclear, or containing a no, counts as "not confirmed". */
    fun isYes(answer: String?): Boolean {
        // A comma inside the answer ("sí, llama") is a pause, not part of the words.
        return answer?.trim()?.trimStart('¡', '¿')?.trimEnd('.', '!', '?')?.lowercase()?.replace(",", " ")
            ?.replace(Regex("\\s+"), " ") in affirmative
    }
}
