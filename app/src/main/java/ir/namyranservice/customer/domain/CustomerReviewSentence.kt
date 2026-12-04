package ir.namyranservice.customer.domain

internal fun customerReviewSentence(service:String,group:String,device:String,brand:String,model:String,
    size:String,plan:String,extras:List<String>):String {
    val subject=listOf(device,brand,model.takeIf(String::isNotBlank)?.let{"مدل $it"},size)
        .filterNotNull().map(String::trim).filter(String::isNotBlank).joinToString(" ")
    val title=listOf(service.ifBlank{"خدمت انتخابی"},subject,plan.takeIf(String::isNotBlank)?.let{"با پکیج «$it»"})
        .filterNotNull().filter(String::isNotBlank).joinToString(" ")
    return listOfNotNull("شما $title را انتخاب کرده‌اید.",
        group.takeIf(String::isNotBlank)?.let{"گروه دستگاه: $it"},
        extras.map(String::trim).filter(String::isNotBlank).distinct().takeIf{it.isNotEmpty()}?.joinToString("، ")?.let{"خدمات تکمیلی: $it"}
    ).joinToString("\n")
}
