package ir.namyranservice.customer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import ir.namyranservice.customer.data.array
import ir.namyranservice.customer.data.objects
import ir.namyranservice.customer.domain.DraftServicePoint
import ir.namyranservice.customer.domain.closestArea
import ir.namyranservice.customer.domain.locationKey
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

@Composable
internal fun ServiceLocationPicker(vm:CustomerViewModel,cities:List<JSONObject>){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val fine=Manifest.permission.ACCESS_FINE_LOCATION
    val coarse=Manifest.permission.ACCESS_COARSE_LOCATION
    fun permitted()=ContextCompat.checkSelfPermission(context,fine)==PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context,coarse)==PackageManager.PERMISSION_GRANTED
    var candidates by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var term by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<DraftServicePoint?>(null) }
    var suggestion by remember { mutableStateOf<JSONObject?>(null) }
    var cityOverride by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var detailOpen by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf("") }

    suspend fun suggest(point:DraftServicePoint) {
        try {
            suggestion=vm.lookupServiceLocation(point)
        } catch(e:CancellationException) { throw e }
        catch(_:Exception){ info="پیشنهاد نشانی در دسترس نیست؛ می‌توانید دستی وارد کنید." }
    }
    fun locate() {
        if(working||vm.busy)return
        val manager=context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if(manager==null||!LocationManagerCompat.isLocationEnabled(manager)){
            showSettings=true
            info="موقعیت‌یابی خاموش است. آن را در تنظیمات دستگاه روشن کنید."
            return
        }
        showSettings=false
        info="در حال دریافت موقعیت دقیق…"
        working=true
        scope.launch {
            try {
                val fix=withTimeoutOrNull(20_000L){serviceCurrentFix(context,manager)}
                if(fix==null){info="موقعیت دریافت نشد؛ دوباره تلاش کنید یا نشانی را دستی وارد کنید.";return@launch}
                val point=DraftServicePoint.fromFix(fix.latitude,fix.longitude,fix.accuracy,
                    (SystemClock.elapsedRealtimeNanos()-fix.elapsedRealtimeNanos)/1_000_000L)
                if(!fix.hasAccuracy()||point==null){info="دقت موقعیت کافی نیست. دوباره تلاش کنید یا نشانی را دستی وارد کنید.";return@launch}
                pending=point
                suggestion=null
                cityOverride=null
                candidates=emptyList()
                detailOpen=true
                info=""
                suggest(point)
            } finally {working=false}
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){
        if(permitted())locate() else info="مجوز موقعیت داده نشد. نشانی را دستی یا از نشانی‌های ذخیره‌شده انتخاب کنید."
    }
    val selectedCenter=vm.config?.optJSONObject("customerMobile")?.optJSONObject("mapCityCenters")?.optJSONArray(vm.city)
    val center=selectedCenter?.let{DraftServicePoint.fromSearch(it.optDouble(0),it.optDouble(1))}
    val existing=DraftServicePoint.fromSearch(vm.latitude.toDoubleOrNull()?:Double.NaN,vm.longitude.toDoubleOrNull()?:Double.NaN)
    val searchCenter=pending?:center?:existing
    Text("موقعیت خدمت",style=MaterialTheme.typography.titleMedium)
    Text("برای پیشنهاد نشانی، نقطه از طریق سرور نامیران بررسی می‌شود و فقط پس از تأیید شما ذخیره می‌شود.",
        style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Button(onClick={ if(permitted())locate() else permission.launch(arrayOf(fine,coarse)) },
            enabled=!working&&!vm.busy,modifier=Modifier.weight(1f)){Text("موقعیت فعلی")}
        if(searchCenter!=null)OutlinedButton(onClick={ detailOpen=true;info="" },
            enabled=!working&&!vm.busy,modifier=Modifier.weight(1f)){Text("جست‌وجوی نشانی")}
    }
    if(showSettings)TextButton(onClick={
        runCatching {context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))}
    }){Text("باز کردن تنظیمات موقعیت")}
    if(existing!=null){
        val accuracy=vm.accuracy.toDoubleOrNull()?.takeIf{it.isFinite()&&it>0}?.toInt()
        Text(if(accuracy!=null)"موقعیت ثبت‌شده · دقت حدود $accuracy متر" else "موقعیت تأییدشدهٔ محل خدمت",
            style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
    }
    if(working&&!detailOpen)LinearProgressIndicator(Modifier.fillMaxWidth())
    if(info.isNotBlank()&&!detailOpen)Text(info,style=MaterialTheme.typography.bodySmall)

    if(detailOpen){
        val guessed=suggestion?.optString("city").orEmpty()
        val knownCity=cities.firstOrNull{
            val label=locationKey(it.optString("title"))
            val city=locationKey(guessed)
            label==city||"شهر $label"==city
        }
        val fallback=if(guessed.isBlank())vm.city else ""
        val chosenId=cityOverride?:knownCity?.optString("id")?:fallback
        val chosenCity=cities.firstOrNull{it.optString("id")==chosenId}
        val suggestedAddress=suggestion?.optString("address").orEmpty()
        val areaTitles=chosenCity?.array("groups")?.objects().orEmpty().flatMap{it.array("areas").objects()}.map{it.optString("title")}
        val suggestedArea=closestArea(suggestedAddress,areaTitles)
        var citiesOpen by remember { mutableStateOf(false) }
        fun discard(){detailOpen=false;pending=null;suggestion=null;candidates=emptyList();cityOverride=null;term="";info=""}
        AlertDialog(onDismissRequest={if(!working)discard()},
            title={Text("انتخاب موقعیت محل خدمت")},
            text={
                Column(Modifier.heightIn(max=450.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    pending?.accuracyMeters?.let { Text("دقت موقعیت: حدود $it متر") }
                    if(suggestedAddress.isNotBlank())Text(suggestedAddress)
                    if(suggestedArea!=null)Text("محلهٔ پیشنهادی: $suggestedArea")
                    if(pending!=null){
                        if(guessed.isNotBlank()&&knownCity==null)Text("شهر پیشنهادی در فهرست خدمات پیدا نشد؛ شهر را بررسی کنید.")
                        Box{
                            OutlinedButton(onClick={citiesOpen=true},enabled=!working){
                                Text(chosenCity?.optString("title")?.let{"شهر: $it"}?:"انتخاب شهر محل خدمت")
                            }
                            DropdownMenu(expanded=citiesOpen,onDismissRequest={citiesOpen=false}) {
                                cities.forEach { city -> DropdownMenuItem(text={Text(city.optString("title"))},onClick={
                                    cityOverride=city.optString("id");citiesOpen=false
                                }) }
                            }
                        }
                    }
                    val region=pending?:searchCenter
                    if(region!=null){
                        OutlinedTextField(term,{term=it.take(150)},label={Text("جست‌وجوی خیابان یا نشانی")},singleLine=true)
                        TextButton(onClick={
                            working=true;info=""
                            scope.launch {
                                try {
                                    candidates=vm.lookupServiceLocation(region,term).array("items").objects()
                                    if(candidates.isEmpty())info="نشانی پیدا نشد."
                                }catch(e:CancellationException){throw e}
                                catch(_:Exception){info="جست‌وجو در دسترس نیست؛ نشانی را دستی وارد کنید."}
                                finally{working=false}
                            }
                        },enabled=!working&&term.trim().length>=3){Text("جست‌وجو")}
                    }
                    candidates.take(10).forEach { place ->
                        val point=DraftServicePoint.fromSearch(place.optDouble("latitude"),place.optDouble("longitude"))
                        if(point!=null)TextButton(onClick={
                            pending=point;suggestion=null;cityOverride=null;candidates=emptyList();working=true;info=""
                            scope.launch { try{suggest(point)} finally{working=false} }
                        },enabled=!working){Text(listOf(place.optString("title"),place.optString("address")).filter{it.isNotBlank()}.joinToString(" · "))}
                    }
                    if(working) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if(info.isNotBlank()) Text(info,style=MaterialTheme.typography.bodySmall)
                    Text("پلاک و واحد را خودتان بازبینی یا وارد کنید.",style=MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton={TextButton(enabled=!working&&!vm.busy&&pending!=null&&chosenCity!=null,onClick={
                val point=pending?:return@TextButton
                val matchingCity=knownCity?.optString("id")==chosenId || guessed.isBlank()
                vm.confirmServiceLocation(point,chosenId,if(matchingCity)suggestedArea else null,
                    if(matchingCity)suggestedAddress.takeIf{it.isNotBlank()} else null)
                discard()
            }){Text("تأیید موقعیت")}},
            dismissButton={TextButton(enabled=!working,onClick={discard()}){Text("ورود دستی")}})
    }
}

@SuppressLint("MissingPermission")
private suspend fun serviceCurrentFix(context:Context,manager:LocationManager):Location? =
    suspendCancellableCoroutine { continuation ->
        val cancellation=CancellationSignal()
        continuation.invokeOnCancellation { cancellation.cancel() }
        try {
            val fine=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
            val coarse=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
            val provider=when {
                fine&&manager.isProviderEnabled(LocationManager.GPS_PROVIDER)->LocationManager.GPS_PROVIDER
                (fine||coarse)&&manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)->LocationManager.NETWORK_PROVIDER
                else->null
            }
            if(provider==null)continuation.resume(null)
            else LocationManagerCompat.getCurrentLocation(manager,provider,cancellation,ContextCompat.getMainExecutor(context)){
                if(continuation.isActive)continuation.resume(it)
            }
        }catch(_:RuntimeException){if(continuation.isActive)continuation.resume(null)}
    }
