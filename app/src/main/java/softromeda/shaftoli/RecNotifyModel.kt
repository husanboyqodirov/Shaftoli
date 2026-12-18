package softromeda.shaftoli

data class RecNotifyModel(
    val title: String,
    val applicantName: String,
    val applicantToken: String,
    val applicantGender: String,
    val date: String,
    val documentId: String,
    val status: String
)
