package ir.namyranservice.customer

import android.app.Application
import android.net.Uri
import ir.namyranservice.customer.domain.ImageRules
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import ir.namyranservice.customer.data.*
import ir.namyranservice.customer.domain.NativeRules
import ir.namyranservice.customer.domain.ServiceRecipientPolicy
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.Executors

internal fun JSONObject.putConfirmedServiceCity(cityId: String): JSONObject = put("service_city", cityId)

class CustomerViewModel(application: Application) : AndroidViewModel(application) {
    private val api = CoreApi()
    private val catalogApi = CoreApi()
    private val trackingRefreshApi = CoreApi()
    private val locationApi = CoreApi()
    private val catalogExecutor = Executors.newSingleThreadExecutor()
    private val catalogPrefs = application.getSharedPreferences("public_catalog_" + BuildConfig.ENVIRONMENT, 0)
    private var catalogLoading = false
    private var catalogUpdatedAt = 0L
    var verifiedEmail by mutableStateOf(""); private set
    var pendingEmail by mutableStateOf(""); private set

    private val extensionApi = CoreApi()

    fun supportTicketsEnabled(): Boolean =
        config?.optJSONObject("customerMobile")?.optJSONObject("features")?.optBoolean("support_tickets", false) == true

    suspend fun customerFeature(feature: String, payload: JSONObject): JSONObject {
        val featureKey = if (feature == "support") "support_tickets" else "partner_stores"
        val flags = config?.optJSONObject("customerMobile")?.optJSONObject("features")
        if ((feature == "support" && flags?.optBoolean(featureKey, false) != true) ||
            (feature != "support" && flags != null && flags.has(featureKey) && !flags.optBoolean(featureKey)))
            throw CoreFailure("feature_disabled", "این قابلیت در تنظیمات سرور فعال نیست.")
        val credentials = auth()
        val response = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (feature == "support") api.post("support", credentials.put("input", payload))
            else extensionApi.customerFeature(feature, credentials.put("input", payload))
        }
        if (!loggedIn || mobile != credentials.optString("mobile")) {
            throw CoreFailure("account_changed", "حساب کاربری تغییر کرده است.")
        }
        return response
    }

    fun refreshEmail(email: String? = null) {
        if(!loggedIn) return
        val payload = auth().put("action", if(email == null) "status" else "send")
        if(email != null) payload.put("email",email.trim())
        launchTask {
            val response = api.customerEmail(payload)
            return@launchTask {
                emailLoaded = true
                verifiedEmail = response.optString("verified_email")
                pendingEmail = response.optString("pending_email")
                if(email != null && pendingEmail.isNotBlank())
                    message = "لینک تأیید برای ارسال پذیرفته شد. صندوق ایمیل را بررسی کنید."
            }
        }
    }

    fun refreshCatalog(force: Boolean = false) {
        val now = android.os.SystemClock.elapsedRealtime()
        if(catalogLoading || (!force && catalogUpdatedAt > 0 && now - catalogUpdatedAt < 60_000)) return
        catalogLoading = true
        catalogExecutor.execute {
            val result = runCatching { catalogApi.config() }.getOrNull()
            if(result != null) catalogPrefs.edit().putString("catalog",result.toString()).apply()
            main.post {
                if(result != null) {
                    config = result
                    catalogUpdatedAt = android.os.SystemClock.elapsedRealtime()
                } else if(force) error = "به‌روزرسانی فهرست خدمات انجام نشد."
                catalogLoading = false
            }
        }
    }
    private val store = SecureStore(application)
    private val imageStore = AttachmentStore(application)
    var images by mutableStateOf<List<JSONObject>>(emptyList()); private set
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf(""); private set
    var message by mutableStateOf(""); private set
    val bundledCatalog = if (BuildConfig.ENVIRONMENT != "stage") JSONObject() else runCatching {
        application.assets.open("stage-home-services.json").bufferedReader().use {
            JSONObject(it.readText())
        }
    }.getOrElse { JSONObject() }
    var config by mutableStateOf(
        runCatching { JSONObject(catalogPrefs.getString("catalog", null) ?: "") }
            .getOrNull()?.takeIf { it.optJSONObject("customerMobile")?.optInt("schema") == 1 }
    ); private set
    private val geography = if (BuildConfig.ENVIRONMENT != "stage") JSONObject() else runCatching {
        application.assets.open("core-geography.json").bufferedReader().use { JSONObject(it.readText()) }
    }.getOrElse { JSONObject() }
    internal val customerCities: List<CustomerCity>
        get() = (config?.optJSONObject("customerMobile")?.optJSONArray("geography")
            ?.objects()?.takeIf { it.isNotEmpty() } ?: geography.array("cities").objects()).mapNotNull {
            val city = CustomerCity(it.optString("id"), it.optString("title"), it.optString("province_id"), it.optString("province"))
            city.takeIf { value -> listOf(value.id, value.title, value.provinceId, value.province).none(String::isBlank) }
        }
    internal var customerCity by mutableStateOf<CustomerCity?>(null)
        private set
    internal fun restoreCustomerCity() {
        val saved = store.read("customer_city_" + mobile)
        customerCity = customerCities.firstOrNull {
            it.id == saved?.optString("id") && it.provinceId == saved?.optString("province")
        }
    }
    internal fun saveCustomerCity(selection: CustomerCity): Boolean {
        if (!loggedIn || selection !in customerCities) return false
        return runCatching {
            store.write("customer_city_" + mobile, JSONObject().put("id", selection.id).put("province", selection.provinceId))
            customerCity = selection
        }.isSuccess
    }
    internal fun localSupport(): Pair<String, String>? {
        val selection = customerCity ?: return null
        val directory = config?.optJSONObject("customerMobile")?.optJSONObject("support") ?: return null
        val cityPhone = supportNumber(directory.optJSONObject("cities")?.optString(selection.id))
        if (cityPhone != null) return selection.title to cityPhone
        val provincePhone = supportNumber(directory.optJSONObject("provinces")?.optString(selection.provinceId))
        return provincePhone?.let { selection.province to it }
    }
    internal fun nationalSupport(): String = supportNumber(config?.optJSONObject("customerMobile")
        ?.optJSONObject("support")?.optString("national")) ?: "09375846363"

    private fun supportNumber(raw: String?): String? = normalizedDigits(raw.orEmpty()).trim()
        .takeIf { it.matches(Regex("[+]?[0-9]{5,15}")) }

    var mobile by mutableStateOf(""); private set
    private var token by mutableStateOf("")
    val hasSavedSession: Boolean get() = token.isNotBlank()
    private var sessionTtlSeconds = 0L
    var rememberedMobile by mutableStateOf(store.read("remembered_mobile")?.optString("mobile").orEmpty())
        private set

    fun rememberMobile(enabled: Boolean, number: String = mobile) {
        rememberedMobile = if (enabled) normalizedDigits(number).filter(Char::isDigit) else ""
        store.write("remembered_mobile", rememberedMobile.takeIf(String::isNotBlank)?.let { JSONObject().put("mobile", it) })
    }

    private fun persistSession(number: String, credential: String, ttl: Long) {
        store.write("session", JSONObject().put("mobile", number).put("token", credential)
            .put("ttl", ttl).put("expires", System.currentTimeMillis() + ttl * 1000L))
    }
    var loggedIn by mutableStateOf(false); private set
    var otpSent by mutableStateOf(false); private set
    var resendAt by mutableLongStateOf(0L); private set
    var requestsLoaded by mutableStateOf(false); private set
    var requests by mutableStateOf<List<JSONObject>>(emptyList()); private set
    var addresses by mutableStateOf<List<JSONObject>>(emptyList()); private set
    var schedule by mutableStateOf<JSONObject?>(null); private set
    var tracking by mutableStateOf<JSONObject?>(null); private set
    var receipt by mutableStateOf<JSONObject?>(null); private set
    var receiptInAccount by mutableStateOf(false); private set
    var pending by mutableStateOf<JSONObject?>(null); private set
    var tab by mutableStateOf("home")
    var creating by mutableStateOf(false)
        private set
    var requestForOther by mutableStateOf(false)
        private set
    var serviceRecipientName by mutableStateOf("")
        private set
    var serviceRecipientMobile by mutableStateOf("")
        private set

    private fun recipientFeatureEnabled(catalog: JSONObject?) = ServiceRecipientPolicy.enabled(
        catalog?.optJSONObject("customerMobile")?.optJSONObject("features")?.opt("service_recipient")
    )
    fun serviceRecipientEnabled(): Boolean = recipientFeatureEnabled(config)
    fun chooseServiceRecipient(forOther: Boolean) {
        if (busy || (forOther && !serviceRecipientEnabled())) return
        if (forOther == requestForOther) return
        if (forOther) requestForOther = true else {
            clearOtherServiceLocation()
            resetServiceRecipient()
        }
        terms = false
        saveDraft()
        dismissError()
    }
    fun editServiceRecipientName(value: String) {
        if (requestForOther && !busy) serviceRecipientName = ServiceRecipientPolicy.displayName(value)
    }
    fun editServiceRecipientMobile(value: String) {
        if (requestForOther && !busy) serviceRecipientMobile = ServiceRecipientPolicy.displayMobile(value)
    }
    private fun resetServiceRecipient() {
        requestForOther = false
        serviceRecipientName = ""
        serviceRecipientMobile = ""
    }
    private fun clearOtherServiceLocation() {
        city = customerCity?.id.orEmpty()
        area = ""
        address = ""
        latitude = ""
        longitude = ""
        accuracy = ""
    }
    fun leaveRequest() {
        if (busy) return
        if (requestForOther || pending?.has("service_recipient") == true) clearOtherServiceLocation()
        resetServiceRecipient()
        creating = false
        saveDraft()
    }
    var step by mutableIntStateOf(0)
    private val displaySettings = store.read("display")
    var appearance by mutableStateOf(displaySettings?.optString("appearance")?.takeIf { it in setOf("dark", "light", "system") }
        ?: if (displaySettings?.has("dark") == true) { if (displaySettings.optBoolean("dark")) "dark" else "light" } else "dark")
        private set
    var dark by mutableStateOf(appearance != "light")
        private set
    fun setAppearance(mode: String, systemDark: Boolean) {
        require(mode in setOf("dark", "light", "system"))
        store.write("display", JSONObject().put("appearance", mode))
        appearance = mode
        updateSystemAppearance(systemDark)
    }
    fun updateSystemAppearance(systemDark: Boolean) {
        dark = when (appearance) { "system" -> systemDark; "light" -> false; else -> true }
    }
    fun setDarkMode(enabled: Boolean) = setAppearance(if (enabled) "dark" else "light", false)

    fun localProfile(): JSONObject = if (loggedIn) store.read("profile_" + mobile) ?: JSONObject() else JSONObject()
    fun saveLocalProfile(fullName: String, birthday: String, photo: String): Boolean {
        if (!loggedIn) return false
        return runCatching {
            store.write("profile_" + mobile, JSONObject().put("name",fullName.trim())
                .put("birthday",birthday.trim()).put("photo",photo))
        }.isSuccess
    }
    var item by mutableStateOf(JSONObject())
    var items by mutableStateOf<List<JSONObject>>(emptyList())
    var accountName by mutableStateOf("")
        private set
    var name by mutableStateOf("")
    var model by mutableStateOf("")
    var description by mutableStateOf("")
    var city by mutableStateOf("")
    var area by mutableStateOf("")
    var address by mutableStateOf("")
    var date by mutableStateOf("")
    var slot by mutableStateOf("")
    var latitude by mutableStateOf("")
    var longitude by mutableStateOf("")
    var accuracy by mutableStateOf("")
    var terms by mutableStateOf(false)

    var lastFailureCode by mutableStateOf("")
        private set
    var otpExpiresAt by mutableLongStateOf(0L)
        private set
    var otpGeneration by mutableIntStateOf(0)
        private set
    private var lastSessionCheck = 0L

    init {
        val saved = store.read("session")
        if (saved != null && saved.optLong("expires") > System.currentTimeMillis()) {
            mobile = saved.optString("mobile"); token = saved.optString("token")
            sessionTtlSeconds = saved.optLong("ttl")
        }
        pending = store.read("pending")
        store.read("draft")?.takeIf { mobile.isNotBlank() && it.optString("owner_mobile")==mobile }?.let { d ->
            images=d.array("images").objects()
            item = d.optJSONObject("item") ?: JSONObject(); items = d.array("items").objects()
            name=d.optString("name"); model=d.optString("model"); description=d.optString("description")
            city=d.optString("city"); area=d.optString("area"); address=d.optString("address")
            date=d.optString("date"); slot=d.optString("slot"); latitude=d.optString("latitude");longitude=d.optString("longitude");accuracy=d.optString("accuracy")
        }
        refresh()
    }
    private fun launchTask(task: () -> (() -> Unit)) {
        if (busy) return
        busy = true; error = ""; lastFailureCode = ""; message = ""
        executor.execute {
            try { val apply = task(); main.post { apply(); busy=false } }
            catch (e: Exception) {
                if(BuildConfig.DEBUG)android.util.Log.w("NamyranStage", "operation_failed:"+e.javaClass.simpleName+":"+(e.cause?.javaClass?.simpleName?:"none")+(if(e is CoreFailure)":"+e.code else ""))
                main.post {
                if (e is CoreFailure && pending != null && NativeRules.rejectedBeforeInsert(e.code)) {
                    // A server-confirmed pre-insert rejection ends this attempt. If it
                    // belonged to this account, return contact only to the in-memory form.
                    val rejected = pending?.takeIf { it.optString("owner_mobile") == mobile }
                        ?.optJSONObject("service_recipient")
                    pending = null
                    store.write("pending", null)
                    resetServiceRecipient()
                    if (rejected?.optString("mode") == "other") {
                        requestForOther = true
                        serviceRecipientName = rejected.optString("name")
                        serviceRecipientMobile = rejected.optString("mobile")
                    }
                    creating = true
                    step = if (e.code.startsWith("nsc_recipient_")) 1 else 0
                }
                if (e is CoreFailure && e.code in setOf("nsc_customer_session_denied","nsc_session_expired","nsc_my_requests_auth")) clearSession()
                if (e is CoreFailure && e.code == "nsc_otp_cooldown") {
                    val seconds = e.details.optLong("remaining_seconds", 60).coerceIn(1, 900)
                    resendAt = System.currentTimeMillis() + seconds * 1000
                }
                lastFailureCode = if (e is CoreFailure) e.code else "network_error"
                error = when(e) { is CoreFailure -> e.message ?: "خطای Core"; else -> "ارتباط با سرور کامل نشد؛ اتصال اینترنت را بررسی و دوباره تلاش کنید." }
                busy=false
            } }
        }
    }
    fun dismissError() { error=""; lastFailureCode="" }
    private fun auth() = JSONObject().put("mobile",mobile).put("verification_token",token)
    private fun clearSession() {
        resetServiceRecipient()
        tab="home"; customerCity=null; accountDetailsRequested=false; emailLoaded=false; verifiedEmail="";pendingEmail="";token=""; sessionTtlSeconds=0; otpSent=false; loggedIn=false; accountName=""; requests=emptyList();addresses=emptyList();addressesLoaded=false;tracking=null
        images=emptyList();if(pending==null)imageStore.clear();receiptInAccount=false;requestsLoaded=false;name="";address="";description="";city="";area="";latitude="";longitude="";accuracy="";model="";item=JSONObject();items=emptyList();terms=false;creating=false;store.write("draft",null);store.write("receipt",null);store.write("session",null);store.write("address_operation",null);api.clearCookies()
    }
    fun refreshOnResume() {
        // Do not disable draft controls for an unrelated account refresh after returning
        // from the photo picker or briefly leaving an already authenticated draft.
        if (loggedIn && creating && pending == null) {
            refreshCatalog()
            return
        }
        refresh()
    }

    fun refresh() {
        if (token.isBlank()) return
        refreshCatalog()
        val elapsed = android.os.SystemClock.elapsedRealtime()
        if (loggedIn && lastSessionCheck > 0 && elapsed - lastSessionCheck < 60_000) return
        launchTask {
            val account = try {
                api.post("otp/session", auth().put("purpose", "customer_service"))
            } catch (e: CoreFailure) {
                // Do not spend another network timeout on a server maintenance page.
                if (e.code.startsWith("non_json_") || e.code == "bootstrap_failed") throw e
                if (e.code == "nsc_session_expired") {
                    return@launchTask {
                        clearSession()
                        error = "نشست حساب پایان یافته است. برای ادامه دوباره وارد شوید."
                    }
                }
                JSONObject()
            } catch (e: java.io.IOException) {
                throw e
            }
            val responseMobile = normalizedDigits(account.optString("mobile")).trim()
                .replace(Regex("^(?:\\+98|0098|98)(?=9[0-9]{9}$)"), "0")
            val responseToken = account.optString("verification_token")
            val matchingAccount = account.optBoolean("success") && responseMobile == mobile &&
                account.optString("purpose", "customer_service") == "customer_service"
            val renewedToken = responseToken.takeIf {
                matchingAccount && (it == token || it.matches(Regex("[A-Za-z0-9]{48}")))
            }
            // A successful account-scoped read also proves the existing credential
            // when Stage cannot return the optional session metadata.
            val credentials = auth().put("verification_token", renewedToken ?: token)
            val rows = if (renewedToken != null) null else try {
                val response = api.post("my-requests", credentials)
                response.optJSONArray("requests")?.takeIf { response.optBoolean("success") }?.objects()
            } catch (e: CoreFailure) {
                if (e.code == "nsc_my_requests_auth" && renewedToken == null) throw e
                null
            } catch (_: java.io.IOException) {
                null
            }
            if (renewedToken == null && rows == null && !loggedIn) {
                throw CoreFailure("session_response_invalid", "بررسی نشست کامل نشد. دوباره تلاش کنید.")
            }
            if (renewedToken != null && sessionTtlSeconds > 0) {
                persistSession(mobile, renewedToken, sessionTtlSeconds)
            }
            return@launchTask {
                if (renewedToken != null) token = renewedToken
                loggedIn = true
                lastSessionCheck = android.os.SystemClock.elapsedRealtime()
                if (rows != null) { requests = rows; requestsLoaded = true }
                if (matchingAccount) {
                    accountName = account.optString("customer_name")
                    if (name.isBlank()) name = accountName
                }
                if (rows == null) main.post { refreshHomeRequests() }
            }
        }
    }

    private fun refreshHomeRequests() {
        if (!loggedIn) return
        launchTask {
            val response = api.post("my-requests", auth())
            if (!response.optBoolean("success") || response.optJSONArray("requests") == null)
                throw CoreFailure("requests_response_invalid", "دریافت درخواست‌ها کامل نشد.")
            return@launchTask { requests = response.array("requests").objects(); requestsLoaded = true }
        }
    }

    suspend fun signInWithGoogle(context: android.content.Context): Boolean {
        if (loggedIn || hasSavedSession || busy) return true
        dismissError()
        try {
            val challenge = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { api.google("challenge") }
            val client = challenge.getString("client_id")
            val nonce = challenge.getString("nonce")
            val csrf = challenge.getString("csrf")
            require(client.matches(Regex("[A-Za-z0-9-]+[.]apps[.]googleusercontent[.]com")) && nonce.length in 32..128)
            val option = com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption.Builder(client)
                .setNonce(nonce).build()
            val request = androidx.credentials.GetCredentialRequest.Builder().addCredentialOption(option).build()
            val credential = androidx.credentials.CredentialManager.create(context).getCredential(context, request).credential
            if (credential !is androidx.credentials.CustomCredential ||
                credential.type != com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
                throw CoreFailure("google_credential_invalid", "پاسخ حساب گوگل معتبر نیست.")
            val idToken = com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.createFrom(credential.data).idToken
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                api.google("login", mapOf("csrf" to csrf, "credential" to idToken))
            }
            if (!result.getBoolean("linked")) {
                message = "حساب گوگل تأیید شد. برای اتصال به پرونده‌ها، شماره همراه را با پیامک تأیید کنید."
                return true
            }
            val session = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                api.post("otp/session", JSONObject().put("purpose", "customer_service"))
            }
            val number = normalizedDigits(session.optString("mobile"))
            val credentialToken = session.optString("verification_token")
            if (!session.optBoolean("success") || !number.matches(Regex("09[0-9]{9}")) ||
                !credentialToken.matches(Regex("[A-Za-z0-9]{48}")) || session.optString("purpose") != "customer_service")
                throw CoreFailure("google_session_invalid", "نشست حساب گوگل تأیید نشد.")
            val ttl = api.sessionLifetime(credentialToken)
            if (ttl > 0) persistSession(number, credentialToken, ttl)
            mobile = number; token = credentialToken; sessionTtlSeconds = ttl
            loggedIn = true; otpSent = false; tab = "home"
            accountName = session.optString("customer_name")
            lastSessionCheck = android.os.SystemClock.elapsedRealtime()
            refreshCatalog()
            main.post { refreshHomeRequests() }
            return true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: androidx.credentials.exceptions.GetCredentialCancellationException) {
            return true
        } catch (_: Exception) {
            return false
        }
    }

    fun sendOtp(number: String, remember: Boolean = false) {
        if (loggedIn || hasSavedSession) return
        val numberClean=normalizedDigits(number).filter { it.isDigit() }
        if(!numberClean.matches(Regex("09[0-9]{9}"))) { error="شماره موبایل معتبر وارد کنید.";return }
        if(System.currentTimeMillis()<resendAt) return
        launchTask {
            val r=api.post("otp/send",JSONObject().put("mobile",numberClean).put("purpose","customer_service").put("website",""))
            if(!r.optBoolean("success")) throw CoreFailure("otp_failed","ارسال کد تأیید نشد.")
            if(r.optBoolean("dev_mode")) throw CoreFailure("otp_dev_mode","Core در حالت کد آزمایشی است؛ ارسال واقعی پیامک تأیید نشد. تنظیم ارسال واقعی باید در Stage اصلاح شود.")
            val until=System.currentTimeMillis()+r.optInt("resend_in",90)*1000L
            val expiresAt = System.currentTimeMillis() + r.getLong("expires_in").coerceIn(1, 600) * 1000
            return@launchTask { otpExpiresAt=expiresAt; otpGeneration++; mobile=numberClean;rememberMobile(remember,numberClean);otpSent=true;resendAt=until;message=r.optString("message") }
        }
    }
    fun editOtpMobile() {
        if (busy || loggedIn || hasSavedSession) return
        otpSent = false
        error = ""
        message = ""
    }

    fun verifyOtp(code: String) {
        if (loggedIn || hasSavedSession || !otpSent) return
        val normalized=normalizedDigits(code).trim()
        if(!normalized.matches(Regex("[0-9]{4}"))) { error="کد چهاررقمی را کامل وارد کنید.";return }
        launchTask {
            val r=api.post("otp/verify",JSONObject().put("mobile",mobile).put("code",normalized).put("purpose","customer_service"))
            val t=r.optString("verification_token")
            if(!r.optBoolean("success")||!t.matches(Regex("[A-Za-z0-9]{48}")))throw CoreFailure("otp_verify_invalid","نشست معتبر دریافت نشد.")
            val ttl = r.getLong("verified_for")
            require(ttl > 0)
            persistSession(mobile, t, ttl)
            return@launchTask {
                tab = "home"
                token = t
                sessionTtlSeconds = ttl
                loggedIn = true
                otpSent = false
                message = "با موفقیت وارد شدید."
                main.post { refresh() }
            }
        }
    }
    fun logout() { launchTask { api.post("otp/logout",auth()); return@launchTask {clearSession();tab="home";message="از حساب خارج شدید."} } }
    fun loadRequests() { if(!loggedIn){tab="profile";return};launchTask {val r=api.post("my-requests",auth()); return@launchTask {requests=r.array("requests").objects();requestsLoaded=true;tab="requests";receipt?.let { rc->receiptInAccount=requests.any { it.optString("tracking_code")==rc.optString("tracking_code") }}} } }
    private var accountDetailsRequested = false
    fun claimAccountDetailsLoad(): Boolean {
        if (accountDetailsRequested) return false
        accountDetailsRequested = true
        return true
    }
    var emailLoaded by mutableStateOf(false)
        private set
    var addressesLoaded by mutableStateOf(false)
        private set

    fun loadAccountDetails() {
        if (!loggedIn) return
        launchTask {
            val addressesResult = runCatching { api.post("customer-addresses", auth().put("action", "list")).array("rows").objects() }
            val emailResult = runCatching { api.customerEmail(auth().put("action", "status")) }
            return@launchTask {
                addressesResult.onSuccess { addresses = it; addressesLoaded = true }
                emailResult.onSuccess {
                    emailLoaded = true
                    verifiedEmail = it.optString("verified_email")
                    pendingEmail = it.optString("pending_email")
                }
                if (addressesResult.isFailure || emailResult.isFailure) message = "بخشی از اطلاعات حساب به‌روز نشد. دوباره تلاش کنید."
            }
        }
    }
    internal suspend fun lookupServiceLocation(point: ir.namyranservice.customer.domain.DraftServicePoint, term: String? = null): JSONObject {
        check(loggedIn)
        val credentials=auth().put("action","geocode").put("mode",if(term==null)"reverse" else "search")
            .put("latitude",point.latitude).put("longitude",point.longitude)
        if(term!=null) credentials.put("term",term.trim().take(150))
        val response=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            locationApi.post("customer-addresses",credentials)
        }
        check(loggedIn && mobile==credentials.optString("mobile") && token==credentials.optString("verification_token"))
        return response
    }

    internal fun confirmServiceLocation(point: ir.namyranservice.customer.domain.DraftServicePoint,
        cityId:String?, areaTitle:String?, streetSuggestion:String?) {
        if(!loggedIn || busy || pending!=null) return
        val currentCities=config?.optJSONObject("customerMobile")?.array("cities")?.objects().orEmpty()
        val acceptedCity=currentCities.firstOrNull{it.optString("id")==cityId} ?: return
        if(city!=cityId){city=acceptedCity.optString("id");area=""}
        val activeAreas=acceptedCity.array("groups").objects()
            .flatMap{it.array("areas").objects()}.map{it.optString("title")}
        if(area.isBlank() && areaTitle!=null && areaTitle in activeAreas) area=areaTitle
        if(address.isBlank() && !streetSuggestion.isNullOrBlank()) address=streetSuggestion
        latitude=point.latitude.toString()
        longitude=point.longitude.toString()
        accuracy=point.accuracyMeters?.toString().orEmpty()
        saveDraft()
    }

    fun loadAddresses() { if(!loggedIn)return;launchTask {val r=api.post("customer-addresses",auth().put("action","list"));return@launchTask {addresses=r.array("rows").objects();addressesLoaded=true}} }
    fun saveRequestAddress(label: String) {
        if (!CustomerRecipientContract.canSaveAddress(requestForOther)) {
            error = "نشانی درخواست شخص دیگر در حساب شما ذخیره نمی‌شود."
            return
        }
        if (!loggedIn || address.trim().length < 8 || latitude.toDoubleOrNull() == null || longitude.toDoubleOrNull() == null) {
            error = "برای ذخیره نشانی، آدرس دقیق و موقعیت آن را وارد کنید."
            return
        }
        val payload = auth().put("action", "save").put("label", label)
            .put("address", address.trim()).put("latitude", latitude).put("longitude", longitude)
        val existing = store.read("address_operation")
        val signature = JSONObject(payload.toString()).apply { remove("verification_token") }.toString()
        val operation = existing?.takeIf { it.optString("signature") == signature }?.optString("id")
            ?: UUID.randomUUID().toString()
        store.write("address_operation", JSONObject().put("signature", signature).put("id", operation))
        launchTask {
            api.post("customer-addresses", payload.put("operation_key", operation))
            val rows = api.post("customer-addresses", auth().put("action", "list")).array("rows").objects()
            return@launchTask {
                store.write("address_operation", null)
                addresses = rows
                message = "نشانی در حساب شما ذخیره شد."
            }
        }
    }

    fun track(code: String) { launchTask {
        val client=store.read("client")?.optString("id") ?: UUID.randomUUID().toString().also{store.write("client",JSONObject().put("id",it))}
        val r=api.post("track",JSONObject().put("tracking_code",code).put("mobile",mobile).put("client_id",client))
        return@launchTask { tracking=r;tab="tracking" }
    } }
    internal fun reviewableEstimate(): TrackingEstimate? =
        if (!loggedIn || token.isBlank()) null else trackingEstimate(config,tracking)

    internal fun submitEstimateDecision(estimateId:Long, approve:Boolean, note:String) {
        val previous=tracking?:return
        if(busy || tab!="tracking" || reviewableEstimate()?.id!=estimateId)return
        val owner=mobile
        val code=previous.optJSONObject("request")?.optString("tracking_code").orEmpty()
        val client=store.read("client")?.optString("id").orEmpty()
        val input=estimateDecisionPayload(previous,estimateId,approve,note,client,token)?:return
        launchTask {
            var confirmed=false
            try {
                confirmed=api.post("cost/decision",input).optBoolean("success")
            } catch (_:Exception) {
                // Unknown delivery or conflict: refresh only, never replay a decision.
            }
            val fresh=try {
                trackingRefreshApi.post("track",JSONObject().put("tracking_code",code).put("mobile",owner)
                    .put("client_id",client).put("session_token",input.getString("session_token")))
                    .takeIf { it.optBoolean("success") && it.optJSONObject("request")?.optString("tracking_code")==code }
            } catch (_:Exception) { null }
            val safe=fresh?:JSONObject(previous.toString()).apply { remove("customer_action_tokens") }
            return@launchTask {
                if(loggedIn && mobile==owner && tab=="tracking" && tracking===previous) {
                    tracking=safe
                    if(confirmed) message=if(approve) "هزینه تأیید شد؛ پرداختی انجام نشد." else "درخواست بازبینی ثبت شد."
                    else error="ثبت تصمیم تأیید نشد. وضعیت و مبلغ تازه را بررسی کنید."
                }
            }
        }
    }

    internal suspend fun refreshTrackingSnapshot(code:String) {
        if(!loggedIn || busy || tab!="tracking")return
        val owner=mobile
        val previous=tracking?:return
        val previousRequest=previous.optJSONObject("request")?:previous
        if(previousRequest.optString("tracking_code")!=code ||
            previousRequest.optString("status") in setOf("completed","cancelled","closed"))return
        val client=store.read("client")?.optString("id")?.takeIf{it.isNotBlank()}?:return
        val session=previous.optString("tracking_session_token").takeIf{it.isNotBlank()}?:return
        val result=try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                trackingRefreshApi.post("track",JSONObject().put("tracking_code",code).put("mobile",owner)
                    .put("client_id",client).put("session_token",session))
            }
        } catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){return}
        if(loggedIn && mobile==owner && tab=="tracking" && tracking===previous &&
            result.optBoolean("success") && result.optJSONObject("request")?.optString("tracking_code")==code){
            tracking=result
        }
    }
    fun startRequest(serviceId: String? = null, category: String? = null, deviceId: String? = null) {
        if(!loggedIn){tab="profile";message="برای ثبت درخواست وارد حساب شوید.";return}
        if(pending!=null)return
        val current = config
        if(current == null) {
            launchTask {
                val fresh = api.config()
                return@launchTask { config = fresh; openRequest(serviceId, category, deviceId, fresh) }
            }
        } else openRequest(serviceId, category, deviceId, current)
    }

    private fun openRequest(serviceId: String?, category: String?, deviceId: String?, catalog: JSONObject) {
        if (serviceId != null && catalog.array("services").objects().none { it.optString("id") == serviceId }) {
            error = "این خدمت در فهرست فعلی فعال نیست."
            return
        }
        val selectedDevice = if (deviceId != null && category != null && serviceId != null) {
            catalog.optJSONObject("categories")?.array(category)?.objects()?.firstOrNull {
                it.optString("id") == deviceId && supportsService(it,serviceId)
            } ?: run {
                error = "این دستگاه برای خدمت انتخاب‌شده در فهرست فعلی فعال نیست."
                return
            }
        } else null
        if(name.isBlank()) name = localProfile().optString("name").ifBlank { accountName }
        if (city.isBlank()) {
            val preferred = customerCity?.id
            if (preferred != null && catalog.optJSONObject("customerMobile")?.array("cities")
                    ?.objects()?.any { it.optString("id") == preferred } == true) city = preferred
        }
        resetServiceRecipient()
        receipt=null;receiptInAccount=false;creating=true;step=0
        if (serviceId != null && item.optString("service_type") != serviceId) changeItem("service_type",serviceId)
        if (category != null && selectedDevice != null) {
            if(item.optString("category") != category) changeItem("category",category)
            if(item.optString("device") != deviceId) chooseDevice(selectedDevice)
        }
    }
    fun changeItem(key:String,value:String) {
        val next=JSONObject(item.toString())
        NativeRules.invalidatedFields(key).forEach(next::remove)
        if(key in setOf("service_type","category","device","brand"))model=""
        next.put(key,value);item=next;saveDraft()
    }
    fun chooseDevice(device:JSONObject) {
        val next=JSONObject(item.toString())
        NativeRules.invalidatedFields("device").forEach(next::remove)
        model=""
        item=next.put("device",device.getString("id")).put("catalog_device_id",device.getInt("catalog_id"))
            .put("catalog_device_version",device.getInt("row_version"))
        saveDraft()
    }
    fun device():JSONObject? = config?.optJSONObject("categories")?.array(item.optString("category"))?.objects()?.find{it.optString("id")==item.optString("device")}
    fun checkItem():String? {
        if(listOf("service_type","category","device","brand").any{item.optString(it).isBlank()})return "خدمت، گروه، دستگاه و برند را انتخاب کنید."
        val brandOptions=config!!.array(if(item.optString("service_type")=="install")"installBrands" else "brands").strings()
        if(item.optString("brand") !in brandOptions)return "برند در Core تغییر کرده است؛ دوباره انتخاب کنید."
        if(NativeRules.isCustomBrand(item.optString("brand"))&&item.optString("custom_brand").trim().length<2)return "نام برند دستگاه را وارد کنید."
        val d=device()?:return "دستگاه در کاتالوگ فعلی Core پیدا نشد؛ دوباره انتخاب کنید."
        if(d.array("subtypes").length()>0&&d.array("subtypes").objects().none{it.optString("id")==item.optString("catalog_subtype_id")})return "زیرنوع دستگاه را انتخاب کنید."
        if(isTv()){
            if(listOf("installation_package","tv_size","tv_bracket").any{item.optString(it).isBlank()})return "جزئیات نصب تلویزیون را کامل کنید."
            if(item.optString("tv_bracket")!="tabletop"&&item.optString("tv_wall").isBlank())return "نوع دیوار را انتخاب کنید."
            val vip=config?.optJSONObject("customerMobile")?.array("tvVipSizes")?.strings().orEmpty()
            if(item.optString("tv_size") in vip&&item.optString("installation_package")!="vip")return "این سایز طبق قوانین Core به پکیج VIP نیاز دارد."
        }
        return null
    }
    fun isTv()=item.optString("service_type")=="install"&&device()?.optString("icon")=="television"
    fun currentItemForReview():JSONObject=currentItem()
    private fun currentItem():JSONObject=JSONObject(item.toString()).apply { if(NativeRules.isCustomBrand(optString("brand")))put("brand",optString("custom_brand").trim());remove("custom_brand") }.put("device_model",model).put("service_location",if(item.optString("service_type")=="install")"onsite" else item.optString("service_location"))
    fun addItem() { val problem=checkItem();if(problem!=null){error=problem;return};if(items.size>=(config!!.getJSONObject("customerMobile").getInt("maxOrderItems")-1)){error="حداکثر ۲۰ دستگاه در هر درخواست مجاز است.";return};items=items+currentItem();item=JSONObject();model="";step=0;saveDraft() }
    fun removeItem(index:Int){items=items.filterIndexed{i,_->i!=index};saveDraft()}
    private fun validationError(stage: Int): String? = when(stage) {
        0 -> checkItem()
        1 -> {
            val cities=config?.optJSONObject("customerMobile")?.array("cities")?.objects().orEmpty()
            when {
                requestForOther && !serviceRecipientEnabled() -> "ثبت برای شخص دیگر فعلاً در دسترس نیست؛ انتخاب درخواست را بررسی کنید."
                requestForOther && ServiceRecipientPolicy.contact(serviceRecipientName, serviceRecipientMobile) == null ->
                    "نام کامل و شماره همراه معتبر شخص دریافت‌کننده را وارد کنید."
                cities.none{it.optString("id")==city} -> "شهر فعال محل خدمت را انتخاب کنید."
                name.trim().length<3 || address.trim().length<8 -> "نام کامل و نشانی دقیق را وارد کنید."
                config?.optBoolean("locationRequired")==true && (latitude.isBlank()||longitude.isBlank()) ->
                    "طبق تنظیم Core، موقعیت محل خدمت الزامی است."
                else -> null
            }
        }
        2 -> if(schedule?.optString("date")!=date ||
            schedule?.array("slots")?.objects()?.none{it.optString("value")==slot&&it.optBoolean("available")}!=false)
            "زمان پیشنهادی معتبر را از سرور دریافت و انتخاب کنید." else null
        else -> null
    }

    fun next() {
        if(busy || step>=3) return
        error=validationError(step).orEmpty()
        if(error.isNotEmpty()) return
        saveDraft()
        step++
    }

    fun getSchedule(value: String) {
        if(busy) return
        val requestedDate=normalizedDigits(value).trim()
        if(requestedDate!=date) slot=""
        date=requestedDate
        schedule=null
        saveDraft()
        launchTask {
            val result=api.schedule(requestedDate)
            return@launchTask {
                schedule=result
                if(result.array("slots").objects().none{it.optString("value")==slot&&it.optBoolean("available")}) slot=""
                saveDraft()
            }
        }
    }
    fun addImages(uris:List<Uri>) {
        if(!loggedIn||pending!=null||uris.isEmpty())return
        val maxFiles=ImageRules.maxFiles(config?.optInt("maxFiles",3)?:3)
        val maxBytes=ImageRules.maxBytes(config?.optInt("maxUploadMB",5)?:5)
        if(images.size+uris.size>maxFiles){error="حداکثر $maxFiles تصویر طبق تنظیمات Core مجاز است.";return}
        launchTask {
            val imported=mutableListOf<JSONObject>()
            try {uris.forEach { imported+=imageStore.import(it,maxBytes) }}
            catch(e:Exception){imported.forEach(imageStore::remove);throw e}
            return@launchTask {images=images+imported;saveDraft()}
        }
    }
    fun imagePreview(meta:JSONObject)=imageStore.preview(meta)
    fun removeImage(id:String) {
        if(busy||pending!=null)return
        images.find{it.optString("id")==id}?.let(imageStore::remove)
        images=images.filter{it.optString("id")!=id};saveDraft()
    }
    fun saveDraft() {
        val isPrivateRecipientLocation = requestForOther || pending?.has("service_recipient") == true
        val draft = JSONObject()
            .put("images", JSONArray(images)).put("owner_mobile", mobile).put("item", item).put("items", JSONArray(items))
            .put("name", name).put("model", model).put("description", description).put("date", date).put("slot", slot)
        store.write("draft", CustomerRecipientContract.draftLocation(
            draft, isPrivateRecipientLocation, city, area, address, latitude, longitude, accuracy))
    }
    fun submit() {
        if(!loggedIn||!terms||busy||pending!=null){error="ورود به حساب و پذیرش شرایط لازم است.";return}
        for(stage in 0..2){
            validationError(stage)?.let{error=it;step=stage;return}
        }
        val cities=config?.optJSONObject("customerMobile")?.array("cities")?.objects().orEmpty()
        val cityTitle=cities.find{it.optString("id")==city}?.optString("title")?:kotlin.run {error="شهر را دوباره انتخاب کنید.";return}
        val allItems=items+currentItem();val primary=allItems.first()
        val payload=JSONObject(primary.toString()).put("order_items",JSONArray(allItems).toString()).put("customer_name",name.trim()).put("problem_description",description)
            .putConfirmedServiceCity(city)
            .put("address",listOf(cityTitle,area,address.trim()).filter{it.isNotBlank()}.joinToString("، "))
            .put("visit_date",date).put("visit_time",slot).put("latitude",latitude).put("longitude",longitude).put("location_accuracy",accuracy)
            .put("terms_accepted","1").put("request_origin",if (BuildConfig.ENVIRONMENT == "stage") "android_stage" else "android_customer").put("submission_token",UUID.randomUUID().toString()).put("owner_mobile",mobile)
        payload.put("vip_required",if(allItems.any{it.optString("installation_package")=="vip"})"1" else "0")
        payload.put("tv_services",primary.optJSONArray("tv_services")?.toString()?:"[]")
        if (!CustomerRecipientContract.attach(payload, requestForOther, serviceRecipientEnabled(),
                serviceRecipientName, serviceRecipientMobile)) {
            error = "اطلاعات دریافت‌کننده را دوباره بررسی کنید."
            step = 1
            return
        }
        payload.put("local_images",JSONArray(images))
        // Only the encrypted, owner-bound pending submission may retain recipient contact;
        // it must travel with the same idempotency key if the network outcome is unclear.
        if (runCatching { store.write("pending", payload) }.isFailure) {
            error = "آماده‌سازی امن درخواست انجام نشد. دوباره تلاش کنید."
            return
        }
        pending = payload
        resetServiceRecipient()
        retryPending()
    }
    fun retryPending() {
        val saved=pending?:return
        if(!loggedIn){tab="profile";return}
        if(saved.optString("owner_mobile")!=mobile){error="ثبت معلق متعلق به حساب دیگری است؛ به همان حساب وارد شوید.";return}
        launchTask {
            if (saved.has("service_recipient") && !recipientFeatureEnabled(api.config())) {
                // Older Core releases would ignore an unknown field. Fail closed, keeping
                // the pending attempt and its idempotency key, rather than retrying for self.
                throw CoreFailure("recipient_flag_unconfirmed",
                    "ثبت برای شخص دیگر فعلاً قابل بررسی نیست؛ درخواست معلق محفوظ است.")
            }
            val payload=JSONObject(saved.toString()).put("mobile",mobile).put("verification_token",token)
            val selected=saved.array("local_images").objects()
            val maxFiles=ImageRules.maxFiles(config?.optInt("maxFiles",3)?:3)
            val maxBytes=ImageRules.maxBytes(config?.optInt("maxUploadMB",5)?:5)
            if(selected.size>maxFiles||selected.any{it.optLong("size")>maxBytes})throw CoreFailure("image_limits_changed","محدودیت تصاویر در Core تغییر کرده است؛ ثبت قبلی را با پشتیبانی بررسی کنید.")
            payload.remove("local_images");payload.remove("owner_mobile")
            val result=api.post("requests",payload,selected,imageStore)
            result.remove("service_recipient") // Never retain contact in the receipt.
            val filesConfirmed=selected.isEmpty()||(!result.optBoolean("duplicate")&&result.array("attachments").length()==selected.size)
            result.put("local_image_count",selected.size).put("local_images_confirmed",filesConfirmed)
            if(!result.optBoolean("success")||result.optInt("request_id")<=0||result.optString("tracking_code").isBlank())throw CoreFailure("submission_invalid","پاسخ ثبت درخواست معتبر نیست. همان درخواست را دوباره بررسی کنید.")
            // Persist the receipt before the read-back, so a list/network failure never loses the tracking code.
            if(!filesConfirmed)result.put("local_unconfirmed_images",JSONArray(selected))
            result.put("local_service_type",saved.optString("service_type"))
                .put("local_device",saved.optString("device"))
                .put("local_proposed_date",saved.optString("visit_date"))
                .put("local_proposed_slot",saved.optString("visit_time"))
            store.write("receipt",result);store.write("pending",null);store.write("draft",null)
            if(filesConfirmed)selected.forEach(imageStore::remove)
            val emailPayload = auth().put("request_id",result.optInt("request_id"))
            var rows:List<JSONObject>?=null
            try {rows=api.post("my-requests",auth()).array("requests").objects()}catch(_:Exception){}
            return@launchTask {receipt=result;pending=null;images=emptyList();receiptInAccount=rows?.any{it.optString("tracking_code")==result.optString("tracking_code")}==true
                if(rows!=null){requests=rows!!;requestsLoaded=true}
                if (saved.has("service_recipient")) clearOtherServiceLocation()
                resetServiceRecipient()
                creating=false;tab="receipt";item=JSONObject();items=emptyList();terms=false;store.write("draft",null)
                sendReceiptEmail(result,emailPayload)
            }
        }
    }
    private fun sendReceiptEmail(result: JSONObject, payload: JSONObject) {
        catalogExecutor.execute {
            val accepted = runCatching { CoreApi().customerEmail(payload,receipt=true).optBoolean("accepted") }.getOrDefault(false)
            if(accepted) main.post {
                if(loggedIn && receipt === result && payload.optString("mobile") == mobile) {
                    val updated = JSONObject(result.toString()).put("tracking_email_accepted",true)
                    receipt = updated
                    runCatching { store.write("receipt",updated) }
                }
            }
        }
    }

    override fun onCleared(){ executor.shutdown();catalogExecutor.shutdown();super.onCleared() }
}
