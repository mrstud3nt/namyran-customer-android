package ir.namyranservice.customer

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import ir.namyranservice.customer.data.array
import ir.namyranservice.customer.data.objects
import ir.namyranservice.customer.domain.TimelineEntry
import ir.namyranservice.customer.domain.TimelineState
import ir.namyranservice.customer.domain.displayTimeline
import kotlinx.coroutines.delay
import org.json.JSONObject

@Composable
internal fun Tracking(vm:CustomerViewModel) {
    val data=vm.tracking?:return
    val request=data.optJSONObject("request")?:data
    val code=request.optString("tracking_code")
    val status=request.optString("status")
    val closed=status in setOf("completed","cancelled","closed")
    val activity=LocalActivity.current as? ComponentActivity
    LaunchedEffect(activity,code,closed) {
        if(activity==null||code.isBlank()||closed)return@LaunchedEffect
        activity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while(true){delay(30_000L);vm.refreshTrackingSnapshot(code)}
        }
    }
    vm.reviewableEstimate()?.let { quote ->
        EstimateReviewCard(quote, vm.busy) { approved, note -> vm.submitEstimateDecision(quote.id, approved, note) }
    }
    TrackingContent(request, onBack = { vm.tab = "requests" })
}

@Composable
internal fun TrackingContent(request: JSONObject, onBack: () -> Unit) {
    val code = request.optString("tracking_code")
    val closed = request.optString("status") in setOf("completed", "cancelled", "closed")
    val work=request.optJSONObject("work")
    val entries=request.array("workflow").objects().mapIndexedNotNull { i,row ->
        val title=row.optString("label").ifBlank{row.optString("title")}.takeIf{it.isNotBlank()}?:return@mapIndexedNotNull null
        val key=row.optString("id").ifBlank { "legacy_$i" }
        val time=when {
            key=="work"||title=="شروع کار"->work?.optString("started_at_label").orEmpty()
            key=="end"||title=="پایان کار"->work?.optString("ended_at_label").orEmpty()
            key=="registered"||title=="ثبت درخواست"->request.optString("created_at_jalali")
            else->row.optString("time_label")
        }
        TimelineEntry(key,title,row.optBoolean("done"),row.optBoolean("active"),time)
    }
    val scheme=MaterialTheme.colorScheme
    val statusLabel=request.optString("status_label")
    OutlinedCard(Modifier.fillMaxWidth(),shape=RoundedCornerShape(26.dp),
        border=BorderStroke(1.dp,scheme.outlineVariant)){
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(
            scheme.primaryContainer,scheme.surface))).padding(18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Route,null,tint=scheme.onPrimaryContainer,modifier=Modifier.size(29.dp))
                Text("پیگیری درخواست",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge,color=scheme.onPrimaryContainer)
            }
            if(code.isNotBlank())Text("کد پیگیری: $code",color=scheme.onSurface)
            statusLabel.takeIf{it.isNotBlank()}?.let{Text(it,fontWeight=FontWeight.SemiBold,color=scheme.onSurface)}
            val device=listOf("service_label","device","brand","device_model").map{request.optString(it)}.filter{it.isNotBlank()}.joinToString(" · ")
            if(device.isNotBlank())Text(device,color=scheme.onSurfaceVariant)
            val date=listOf("visit_date_jalali","visit_time").map{request.optString(it)}.filter{it.isNotBlank()}.joinToString(" · ")
            if(date.isNotBlank())Text("زمان مراجعه: $date",color=scheme.onSurfaceVariant)
        }
    }
    OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
        Text("بازگشت به درخواست‌ها")
    }
    if(entries.isEmpty())return
    Text("مراحل درخواست",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
    OutlinedCard(Modifier.fillMaxWidth(),shape=RoundedCornerShape(25.dp)){
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
            displayTimeline(entries,closed).forEach { row ->
                val current=row.state==TimelineState.CURRENT
                val done=row.state==TimelineState.COMPLETED
                Surface(modifier = Modifier.testTag("tracking-step-${row.entry.id}"),
                    shape=RoundedCornerShape(16.dp),color=if(current)scheme.secondaryContainer else scheme.surface) {
                    Row(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=8.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        val color=if(current)scheme.onSecondaryContainer else if(done)scheme.primary else scheme.onSurfaceVariant
                        Surface(shape=CircleShape,color=if(current)scheme.secondary else if(done)scheme.primaryContainer else scheme.surfaceVariant) {
                            Box(Modifier.size(32.dp),contentAlignment=Alignment.Center){
                                Icon(when{current->Icons.Outlined.Schedule;done->Icons.Outlined.Check;else->Icons.Outlined.RadioButtonUnchecked},
                                    null,tint=if(current)scheme.onSecondary else if(done)scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                                    modifier=Modifier.size(18.dp))
                            }
                        }
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                            Text(row.entry.title,color=color,fontWeight=if(current||done) FontWeight.Bold else FontWeight.Medium)
                            if(row.entry.time.isNotBlank())Text(row.entry.time,color=color,style=MaterialTheme.typography.labelSmall)
                        }
                        Text(when{current->"مرحلهٔ فعلی";done->"انجام شد";closed->"انجام نشده";else->"در انتظار"},color=color,style=MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
internal fun EstimateReviewCard(quote: TrackingEstimate, busy: Boolean, submit: (Boolean,String) -> Unit) {
    var decision by remember(quote.id, quote.total) { mutableStateOf<Boolean?>(null) }
    var note by remember(quote.id, quote.total) { mutableStateOf("") }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("بررسی اعلام هزینه", fontWeight=FontWeight.Bold)
            Text("مبلغ اعلام‌شده: ${quote.total}")
            if (quote.description.isNotBlank()) Text(quote.description)
            Text("تأیید هزینه، پرداخت انجام نمی‌دهد.")
            Button(enabled=!busy,onClick={decision=true}) { Text("بررسی برای تأیید") }
            OutlinedButton(enabled=!busy,onClick={decision=false}) { Text("درخواست بازبینی") }
        }
    }
    val approve=decision ?: return
    AlertDialog(onDismissRequest={decision=null},
        title={Text(if(approve) "تأیید هزینه" else "درخواست بازبینی هزینه")},
        text={Column {
            Text("مبلغ اعلام‌شده: ${quote.total}")
            if(approve) Text("با تأیید این مبلغ، هیچ پرداختی انجام نمی‌شود.")
            else OutlinedTextField(note,{note=it.take(300)},label={Text("دلیل بازبینی")})
        }},
        confirmButton={TextButton(enabled=!busy&&(approve||note.trim().length>=3),onClick={
            decision=null
            submit(approve,if(approve) "" else note.trim())
            note=""
        }){Text(if(approve) "تأیید همین مبلغ" else "ارسال درخواست بازبینی")}},
        dismissButton={TextButton(onClick={decision=null}){Text("انصراف")}})
}
