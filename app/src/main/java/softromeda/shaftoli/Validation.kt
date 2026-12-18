package softromeda.shaftoli

/**
 * Input checks used by the sign-up, profile and vacancy forms.
 * Kept free of Android classes so they can be unit tested on the JVM.
 */
object Validation {
    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_NAME_LENGTH = 80
    const val MAX_TEXT_LENGTH = 2000

    private val EMAIL = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val PHONE = Regex("^\\+?[0-9 ()-]{7,20}$")
    private val URL = Regex("^(https?://)?[A-Za-z0-9.-]+\\.[A-Za-z]{2,}(/\\S*)?$")

    fun isValidEmail(value: String): Boolean = EMAIL.matches(value.trim())

    /** At least 8 characters with at least one letter and one digit. */
    fun isStrongPassword(value: String): Boolean =
        value.length >= MIN_PASSWORD_LENGTH &&
            value.any { it.isLetter() } &&
            value.any { it.isDigit() }

    /** Empty is allowed (the field is optional); otherwise it must look like a phone number. */
    fun isValidPhone(value: String): Boolean = value.isBlank() || PHONE.matches(value.trim())

    /** Empty is allowed (the field is optional); otherwise it must look like a web address. */
    fun isValidWebsite(value: String): Boolean = value.isBlank() || URL.matches(value.trim())

    fun isValidName(value: String): Boolean =
        value.isNotBlank() && value.trim().length <= MAX_NAME_LENGTH

    /** A positive whole or decimal amount such as "4500" or "4500.50". */
    fun parseSalary(value: String): Double? =
        value.trim().replace(",", "").toDoubleOrNull()?.takeIf { it >= 0 }

    /** Writes a salary back as plain text, without a trailing ".0" for whole amounts. */
    fun formatSalary(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
}
