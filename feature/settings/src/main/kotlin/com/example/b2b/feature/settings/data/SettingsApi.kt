package com.example.b2b.feature.settings.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Vòng 6 — contract `price-policy` / `eticket-config` / `email-config` (`ARCHITECTURE.md §5`), **PascalCase**.
 * Không dùng: `price-policy/{id}/status`, `mail-server-config/test` (ngoài phạm vi), nhóm `email-type-config` (web không có UI).
 * Body là data class **không giá trị mặc định** — `ApiJson.encodeDefaults=false` bỏ field có mặc định; field null bị bỏ
 * (`explicitNulls=false`) — BE bind thiếu = null.
 */
interface SettingsApi {
    @GET("price-policy/list")
    suspend fun policies(
        @Query("policyKind") kind: String,
        @Query("keyword") keyword: String?,
        @Query("pageNumber") page: Int,
        @Query("pageSize") pageSize: Int,
    ): PolicyListDto

    @GET("price-policy/{id}")
    suspend fun policy(@Path("id") id: Int): PolicyDto

    @POST("price-policy/save")
    suspend fun savePolicy(@Body body: PolicyBody): SaveResultDto

    @DELETE("price-policy/{id}")
    suspend fun deletePolicy(@Path("id") id: Int): SaveResultDto

    @GET("eticket-template-config/templates")
    suspend fun ticketTemplates(): List<TicketTemplateDto>

    @GET("eticket-template-config/get")
    suspend fun ticketConfig(): TicketConfigDto

    @POST("eticket-template-config/save")
    suspend fun saveTicketConfig(@Body body: TicketConfigBody): SaveResultDto

    @GET("eticket-template-config/history")
    suspend fun ticketHistory(): List<HistoryDto>

    @GET("email-template-config/get")
    suspend fun emailConfig(): EmailConfigDto

    @POST("email-template-config/save")
    suspend fun saveEmailConfig(@Body body: EmailConfigBody): SaveResultDto

    @GET("email-template-config/preview")
    suspend fun emailPreview(
        @Query("emailType") emailType: String,
        @Query("lang") lang: String,
        @Query("format") format: String,
    ): PreviewDto

    @Multipart
    @POST("email-template-config/upload-logo-image")
    suspend fun uploadLogo(@Part image: MultipartBody.Part): UploadDto

    @Multipart
    @POST("email-template-config/upload-header-image")
    suspend fun uploadHeader(@Part image: MultipartBody.Part): UploadDto

    @GET("mail-server-config/get")
    suspend fun mailServer(): MailServerDto

    @POST("mail-server-config/save")
    suspend fun saveMailServer(@Body body: MailServerBody): SaveResultDto

    @GET("mail-server-config/history")
    suspend fun mailHistory(): List<HistoryDto>
}

/** `{success}` (chính sách, email, mail server) hoặc `{"Success":true}` viết hoa (mẫu vé) — đọc cả hai. */
@Serializable
data class SaveResultDto(
    val success: Boolean? = null,
    @SerialName("Success") val successUpper: Boolean? = null,
    val id: Int? = null,
    val message: String? = null,
) {
    val ok: Boolean get() = success == true || successUpper == true
}

@Serializable
data class UploadDto(val url: String? = null)

@Serializable
data class HistoryDto(
    @SerialName("ChangedBy") val changedBy: String? = null,
    @SerialName("ChangedAt") val changedAt: String? = null,
    @SerialName("Description") val description: String? = null,
)

@Serializable
data class PreviewDto(val html: String? = null)

// ── Chính sách giá ─────────────────────────────────────────────────────────────

@Serializable
data class PolicyListDto(
    @SerialName("Items") val items: List<PolicyDto> = emptyList(),
    @SerialName("TotalCount") val totalCount: Int = 0,
    @SerialName("PageNumber") val pageNumber: Int = 1,
    @SerialName("PageSize") val pageSize: Int = 20,
)

@Serializable
data class PolicyDto(
    @SerialName("Id") val id: Int = 0,
    @SerialName("PolicyKind") val policyKind: String? = null,
    @SerialName("Name") val name: String? = null,
    @SerialName("SystemCode") val systemCode: String? = null,
    @SerialName("EffectiveDate") val effectiveDate: String? = null,
    @SerialName("ExpiryDate") val expiryDate: String? = null,
    @SerialName("Status") val status: Boolean = false,
    @SerialName("PartnerScope") val partnerScope: String? = null,
    @SerialName("PartnerGroupCode") val partnerGroupCode: String? = null,
    @SerialName("PartnerCode") val partnerCode: String? = null,
    @SerialName("CreatedByName") val createdByName: String? = null,
    @SerialName("CreatedDate") val createdDate: String? = null,
    @SerialName("UpdatedByName") val updatedByName: String? = null,
    @SerialName("UpdatedDate") val updatedDate: String? = null,
    @SerialName("DomFormulaType") val domFormulaType: String? = null,
    @SerialName("DomFormula") val domFormula: String? = null,
    @SerialName("DomFeeAdt") val domFeeAdt: Double? = null,
    @SerialName("DomFeeChd") val domFeeChd: Double? = null,
    @SerialName("DomFeeInf") val domFeeInf: Double? = null,
    @SerialName("IntlFormulaType") val intlFormulaType: String? = null,
    @SerialName("IntlFormula") val intlFormula: String? = null,
    @SerialName("IntlFeeAdt") val intlFeeAdt: Double? = null,
    @SerialName("IntlFeeChd") val intlFeeChd: Double? = null,
    @SerialName("IntlFeeInf") val intlFeeInf: Double? = null,
    @SerialName("Rules") val rules: List<RuleDto> = emptyList(),
)

@Serializable
data class RuleDto(
    @SerialName("Id") val id: Int = 0,
    @SerialName("Priority") val priority: Int = 1,
    @SerialName("Airline") val airline: String? = null,
    @SerialName("TicketClass") val ticketClass: String? = null,
    @SerialName("BookingClass") val bookingClass: String? = null,
    @SerialName("TripKind") val tripKind: String? = null,
    @SerialName("PaxType") val paxType: String? = null,
    @SerialName("FlightType") val flightType: String? = null,
    @SerialName("DepartType") val departType: String? = null,
    @SerialName("Depart") val depart: String? = null,
    @SerialName("ArrivalType") val arrivalType: String? = null,
    @SerialName("Arrival") val arrival: String? = null,
    @SerialName("DepartureFrom") val departureFrom: String? = null,
    @SerialName("DepartureTo") val departureTo: String? = null,
    @SerialName("FeeAdt") val feeAdt: Double? = null,
    @SerialName("FeeChd") val feeChd: Double? = null,
    @SerialName("FeeInf") val feeInf: Double? = null,
)

@Serializable
data class RuleBody(
    @SerialName("Id") val id: Int,
    @SerialName("Priority") val priority: Int,
    @SerialName("Airline") val airline: String,
    @SerialName("TicketClass") val ticketClass: String,
    @SerialName("BookingClass") val bookingClass: String,
    @SerialName("TripKind") val tripKind: String,
    @SerialName("PaxType") val paxType: String,
    @SerialName("FlightType") val flightType: String,
    @SerialName("DepartType") val departType: String,
    @SerialName("Depart") val depart: String,
    @SerialName("ArrivalType") val arrivalType: String,
    @SerialName("Arrival") val arrival: String,
    @SerialName("DepartureFrom") val departureFrom: String?,
    @SerialName("DepartureTo") val departureTo: String?,
    @SerialName("FeeAdt") val feeAdt: Double,
    @SerialName("FeeChd") val feeChd: Double,
    @SerialName("FeeInf") val feeInf: Double,
)

@Serializable
data class PolicyBody(
    @SerialName("Id") val id: Int,
    @SerialName("PolicyKind") val policyKind: String,
    @SerialName("Name") val name: String,
    @SerialName("SystemCode") val systemCode: String,
    @SerialName("EffectiveDate") val effectiveDate: String,
    @SerialName("ExpiryDate") val expiryDate: String?,
    @SerialName("Status") val status: Boolean,
    @SerialName("PartnerScope") val partnerScope: String,
    @SerialName("PartnerGroupCode") val partnerGroupCode: String?,
    @SerialName("PartnerCode") val partnerCode: String?,
    @SerialName("DomFormulaType") val domFormulaType: String,
    @SerialName("DomFormula") val domFormula: String,
    @SerialName("DomFeeAdt") val domFeeAdt: Double,
    @SerialName("DomFeeChd") val domFeeChd: Double,
    @SerialName("DomFeeInf") val domFeeInf: Double,
    @SerialName("IntlFormulaType") val intlFormulaType: String,
    @SerialName("IntlFormula") val intlFormula: String,
    @SerialName("IntlFeeAdt") val intlFeeAdt: Double,
    @SerialName("IntlFeeChd") val intlFeeChd: Double,
    @SerialName("IntlFeeInf") val intlFeeInf: Double,
    @SerialName("Rules") val rules: List<RuleBody>,
)

// ── Mẫu vé ─────────────────────────────────────────────────────────────────────

@Serializable
data class TicketTemplateDto(
    @SerialName("TemplateType") val templateType: String = "",
    @SerialName("DisplayName") val displayName: String? = null,
    @SerialName("TemplateHtml") val templateHtml: String? = null,
    @SerialName("IsCustom") val isCustom: Boolean = false,
)

/** 20 field của `eticket-template-config/get` (body `save` là [TicketConfigBody] — cùng field, không mặc định). */
@Serializable
data class TicketConfigDto(
    @SerialName("TemplateType") val templateType: String = "ClassicBlue",
    @SerialName("CustomTemplateUrl") val customTemplateUrl: String = "",
    @SerialName("PrimaryColor") val primaryColor: String = "",
    @SerialName("ShowTicketNumber") val showTicketNumber: Boolean = false,
    @SerialName("ShowFareClass") val showFareClass: Boolean = false,
    @SerialName("ShowPrice") val showPrice: Boolean = false,
    @SerialName("ShowDateOfBirth") val showDateOfBirth: Boolean = false,
    @SerialName("ShowGender") val showGender: Boolean = false,
    @SerialName("HasHeader") val hasHeader: Boolean = false,
    @SerialName("LogoUrl") val logoUrl: String = "",
    @SerialName("AgencyName") val agencyName: String = "",
    @SerialName("AgencyWebsite") val agencyWebsite: String = "",
    @SerialName("AgencyHotline") val agencyHotline: String = "",
    @SerialName("HasRemark") val hasRemark: Boolean = false,
    @SerialName("RemarkText") val remarkText: String = "",
    @SerialName("HasFooter") val hasFooter: Boolean = false,
    @SerialName("FooterAddress") val footerAddress: String = "",
    @SerialName("FooterHotline") val footerHotline: String = "",
    @SerialName("FooterEmail") val footerEmail: String = "",
    @SerialName("FooterWebsite") val footerWebsite: String = "",
)

/** Body `eticket-template-config/save` — luôn gửi đủ 20 field, kiểm ở app trước khi gửi. */
@Serializable
data class TicketConfigBody(
    @SerialName("TemplateType") val templateType: String,
    @SerialName("CustomTemplateUrl") val customTemplateUrl: String,
    @SerialName("PrimaryColor") val primaryColor: String,
    @SerialName("ShowTicketNumber") val showTicketNumber: Boolean,
    @SerialName("ShowFareClass") val showFareClass: Boolean,
    @SerialName("ShowPrice") val showPrice: Boolean,
    @SerialName("ShowDateOfBirth") val showDateOfBirth: Boolean,
    @SerialName("ShowGender") val showGender: Boolean,
    @SerialName("HasHeader") val hasHeader: Boolean,
    @SerialName("LogoUrl") val logoUrl: String,
    @SerialName("AgencyName") val agencyName: String,
    @SerialName("AgencyWebsite") val agencyWebsite: String,
    @SerialName("AgencyHotline") val agencyHotline: String,
    @SerialName("HasRemark") val hasRemark: Boolean,
    @SerialName("RemarkText") val remarkText: String,
    @SerialName("HasFooter") val hasFooter: Boolean,
    @SerialName("FooterAddress") val footerAddress: String,
    @SerialName("FooterHotline") val footerHotline: String,
    @SerialName("FooterEmail") val footerEmail: String,
    @SerialName("FooterWebsite") val footerWebsite: String,
)

// ── Email mẫu + mail server ────────────────────────────────────────────────────

@Serializable
data class EmailConfigDto(
    @SerialName("Template") val template: String? = null,
    @SerialName("PrimaryColor") val primaryColor: String? = null,
    @SerialName("TicketFormat") val ticketFormat: String? = null,
    @SerialName("AttachmentMode") val attachmentMode: String? = null,
    @SerialName("ShowHeader") val showHeader: Boolean? = null,
    @SerialName("ShowFooter") val showFooter: Boolean? = null,
    @SerialName("ShowPrice") val showPrice: Boolean? = null,
    @SerialName("ShowSeatClass") val showSeatClass: Boolean? = null,
    @SerialName("ShowBookingCode") val showBookingCode: Boolean? = null,
    @SerialName("ShowDob") val showDob: Boolean? = null,
    @SerialName("ShowGender") val showGender: Boolean? = null,
    @SerialName("CustomHeader") val customHeader: String? = null,
    @SerialName("HeaderImageUrl") val headerImageUrl: String? = null,
    @SerialName("LogoUrl") val logoUrl: String? = null,
    @SerialName("CustomRemark") val customRemark: String? = null,
    @SerialName("CustomFooter") val customFooter: String? = null,
)

@Serializable
data class EmailConfigBody(
    @SerialName("Template") val template: String,
    @SerialName("PrimaryColor") val primaryColor: String,
    @SerialName("TicketFormat") val ticketFormat: String,
    @SerialName("AttachmentMode") val attachmentMode: String,
    @SerialName("ShowHeader") val showHeader: Boolean,
    @SerialName("ShowFooter") val showFooter: Boolean,
    @SerialName("ShowPrice") val showPrice: Boolean,
    @SerialName("ShowSeatClass") val showSeatClass: Boolean,
    @SerialName("ShowBookingCode") val showBookingCode: Boolean,
    @SerialName("ShowDob") val showDob: Boolean,
    @SerialName("ShowGender") val showGender: Boolean,
    @SerialName("CustomHeader") val customHeader: String?,
    @SerialName("HeaderImageUrl") val headerImageUrl: String?,
    @SerialName("LogoUrl") val logoUrl: String?,
    @SerialName("CustomRemark") val customRemark: String?,
    @SerialName("CustomFooter") val customFooter: String?,
)

@Serializable
data class MailServerDto(
    @SerialName("Provider") val provider: String? = null,
    @SerialName("Host") val host: String? = null,
    @SerialName("Email") val email: String? = null,
    @SerialName("Username") val username: String? = null,
    @SerialName("Password") val password: String? = null,
    @SerialName("Port") val port: Int? = null,
    @SerialName("UseSsl") val useSsl: Boolean? = null,
    @SerialName("SenderName") val senderName: String? = null,
    @SerialName("CcEmail") val ccEmail: String? = null,
)

@Serializable
data class MailServerBody(
    @SerialName("Provider") val provider: String,
    @SerialName("Host") val host: String?,
    @SerialName("Email") val email: String?,
    @SerialName("Username") val username: String?,
    @SerialName("Password") val password: String?,
    @SerialName("Port") val port: Int?,
    /** Luôn gửi bool — Provider "None" + `UseSsl` null → BE 500 (`ARCHITECTURE.md §6` "Mail server: Không sử dụng"). */
    @SerialName("UseSsl") val useSsl: Boolean,
    @SerialName("SenderName") val senderName: String?,
    @SerialName("CcEmail") val ccEmail: String?,
)
