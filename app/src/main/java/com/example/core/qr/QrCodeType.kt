package com.example.core.qr

import android.net.Uri

enum class QrCategory(val label: String) {
    IDENTITY("Personal & Contact"),
    COMMUNICATION("Communication & Web"),
    PAYMENTS("Payments & Business"),
    CONNECTIVITY("Wi-Fi & Location"),
    MEDIA("Media & Documents"),
    UTILITY("Events, Apps & Emergency")
}

data class QrFieldSpec(
    val key: String,
    val label: String,
    val hint: String,
    val required: Boolean = true,
    val multiline: Boolean = false
)

/**
 * All 25 Universal QR / SYQR code types with structured field definitions and canonical payload serialization.
 */
enum class QrCodeType(
    val code: Int,
    val title: String,
    val category: QrCategory,
    val fields: List<QrFieldSpec>
) {
    TEXT(1, "Text QR", QrCategory.UTILITY, listOf(
        QrFieldSpec("text", "Text Content", "Enter message or note", multiline = true)
    )),
    PERSONAL(2, "Personal QR", QrCategory.IDENTITY, listOf(
        QrFieldSpec("name", "Full Name", "Alex Rivera"),
        QrFieldSpec("role", "Bio / Role", "Product Architect", required = false),
        QrFieldSpec("phone", "Phone", "+1 555 0140", required = false),
        QrFieldSpec("email", "Email", "alex@syqr.io", required = false),
        QrFieldSpec("web", "Website", "https://syqr.io", required = false)
    )),
    CONTACT(3, "Contact QR", QrCategory.IDENTITY, listOf(
        QrFieldSpec("firstName", "First Name", "Jordan"),
        QrFieldSpec("lastName", "Last Name", "Lee", required = false),
        QrFieldSpec("org", "Organization", "SYQR Labs", required = false),
        QrFieldSpec("title", "Job Title", "Lead Engineer", required = false),
        QrFieldSpec("phone", "Mobile Number", "+1 555 0199"),
        QrFieldSpec("email", "Email", "jordan@syqr.io", required = false),
        QrFieldSpec("address", "Address", "420 Orbit Ave, Neo City", required = false)
    )),
    MOBILE(4, "Mobile Number QR", QrCategory.COMMUNICATION, listOf(
        QrFieldSpec("phone", "Phone Number", "+15550123456")
    )),
    EMAIL(5, "Email QR", QrCategory.COMMUNICATION, listOf(
        QrFieldSpec("to", "Recipient Email", "hello@syqr.io"),
        QrFieldSpec("subject", "Subject", "Hello from SYQR", required = false),
        QrFieldSpec("body", "Message Body", "Sent via Smart Your QR", required = false, multiline = true)
    )),
    WEBSITE(6, "Website QR", QrCategory.COMMUNICATION, listOf(
        QrFieldSpec("url", "Website URL", "https://example.com")
    )),
    SOCIAL(7, "Social Media QR", QrCategory.COMMUNICATION, listOf(
        QrFieldSpec("platform", "Platform (Instagram/X/LinkedIn/GitHub/YouTube)", "GitHub"),
        QrFieldSpec("handle", "Username or Profile URL", "syqr-official")
    )),
    UPI_PAYMENT(8, "UPI Payment QR", QrCategory.PAYMENTS, listOf(
        QrFieldSpec("vpa", "Payee UPI ID (VPA)", "merchant@upi"),
        QrFieldSpec("name", "Payee Name", "SYQR Store"),
        QrFieldSpec("amount", "Amount (INR, optional)", "499.00", required = false),
        QrFieldSpec("note", "Transaction Note", "Order #1024", required = false)
    )),
    BANK_PAYMENT(9, "Bank Payment Link QR", QrCategory.PAYMENTS, listOf(
        QrFieldSpec("paymentUrl", "Verified Payment Gateway URL", "https://pay.example.com/inv/889"),
        QrFieldSpec("beneficiary", "Beneficiary Name", "SYQR Technologies", required = false),
        QrFieldSpec("reference", "Reference / Invoice ID", "INV-2026-01", required = false)
    )),
    WIFI(10, "Wi-Fi QR", QrCategory.CONNECTIVITY, listOf(
        QrFieldSpec("ssid", "Network Name (SSID)", "SYQR_5G"),
        QrFieldSpec("security", "Encryption (WPA / WEP / nopass)", "WPA"),
        QrFieldSpec("password", "Password", "SecurePass123", required = false),
        QrFieldSpec("hidden", "Hidden Network (true/false)", "false", required = false)
    )),
    GPS_LOCATION(11, "GPS Location QR", QrCategory.CONNECTIVITY, listOf(
        QrFieldSpec("lat", "Latitude", "37.4220"),
        QrFieldSpec("lng", "Longitude", "-122.0841"),
        QrFieldSpec("label", "Location Label", "SYQR HQ", required = false)
    )),
    GOOGLE_MAPS(12, "Google Maps QR", QrCategory.CONNECTIVITY, listOf(
        QrFieldSpec("query", "Place Name or Lat,Lng", "37.4220,-122.0841")
    )),
    BUSINESS_PROFILE(13, "Business Profile QR", QrCategory.PAYMENTS, listOf(
        QrFieldSpec("businessName", "Business Name", "SYQR Studio"),
        QrFieldSpec("category", "Category", "Software & Design", required = false),
        QrFieldSpec("phone", "Business Phone", "+1 555 0100"),
        QrFieldSpec("email", "Business Email", "contact@syqr.io", required = false),
        QrFieldSpec("website", "Website", "https://syqr.io", required = false),
        QrFieldSpec("hours", "Hours", "Mon-Fri 09:00-18:00", required = false)
    )),
    PRODUCT(14, "Product QR", QrCategory.PAYMENTS, listOf(
        QrFieldSpec("sku", "Product SKU / Code", "SYQR-PRO-01"),
        QrFieldSpec("name", "Product Name", "Starmoon Scanner Pro"),
        QrFieldSpec("brand", "Brand", "SYQR"),
        QrFieldSpec("price", "Price", "$149.00", required = false),
        QrFieldSpec("url", "Product Info URL", "https://syqr.io/products/pro", required = false)
    )),
    SERVICE(15, "Service QR", QrCategory.PAYMENTS, listOf(
        QrFieldSpec("serviceName", "Service Name", "Enterprise QR Audit"),
        QrFieldSpec("provider", "Provider", "SYQR Security Labs"),
        QrFieldSpec("rate", "Pricing / Rate", "$99/session", required = false),
        QrFieldSpec("bookingUrl", "Booking / Info URL", "https://syqr.io/book", required = false),
        QrFieldSpec("contact", "Contact Phone/Email", "support@syqr.io", required = false)
    )),
    PDF(16, "PDF QR", QrCategory.MEDIA, listOf(
        QrFieldSpec("url", "Hosted PDF URL", "https://example.com/brochure.pdf"),
        QrFieldSpec("title", "Document Title", "SYQR Whitepaper", required = false)
    )),
    IMAGE(17, "Image QR", QrCategory.MEDIA, listOf(
        QrFieldSpec("url", "Hosted Image URL", "https://example.com/poster.png")
    )),
    VIDEO(18, "Video QR", QrCategory.MEDIA, listOf(
        QrFieldSpec("url", "Hosted Video URL", "https://example.com/demo.mp4")
    )),
    AUDIO(19, "Audio QR", QrCategory.MEDIA, listOf(
        QrFieldSpec("url", "Hosted Audio URL", "https://example.com/track.mp3")
    )),
    DOCUMENT(20, "Document QR", QrCategory.MEDIA, listOf(
        QrFieldSpec("url", "Hosted Document URL", "https://example.com/spec.docx"),
        QrFieldSpec("docName", "Document Name", "Technical Spec", required = false)
    )),
    MULTI_LINK(21, "Multi-Link QR", QrCategory.COMMUNICATION, listOf(
        QrFieldSpec("title", "Hub Title", "My SYQR Links"),
        QrFieldSpec("link1", "Primary Link", "https://syqr.io"),
        QrFieldSpec("link2", "Secondary Link", "https://github.com/syqr", required = false),
        QrFieldSpec("link3", "Third Link", "https://linkedin.com/in/syqr", required = false)
    )),
    WHATSAPP(22, "WhatsApp QR", QrCategory.COMMUNICATION, listOf(
        QrFieldSpec("phone", "WhatsApp Number (with country code, digits)", "15550123456"),
        QrFieldSpec("message", "Pre-filled Message", "Hi! Scanning your SYQR code.", required = false)
    )),
    APP_DOWNLOAD(23, "App Download QR", QrCategory.UTILITY, listOf(
        QrFieldSpec("appName", "App Name", "SYQR Mobile"),
        QrFieldSpec("storeUrl", "Play Store / App Store URL", "https://play.google.com/store/apps/details?id=com.aistudio.syqr.kzmpxq")
    )),
    EVENT(24, "Event QR", QrCategory.UTILITY, listOf(
        QrFieldSpec("summary", "Event Title", "SYQR Launch Summit"),
        QrFieldSpec("location", "Venue / Link", "Auditorium A"),
        QrFieldSpec("start", "Start (YYYYMMDDTHHMMSSZ)", "20261220T100000Z"),
        QrFieldSpec("end", "End (YYYYMMDDTHHMMSSZ)", "20261220T120000Z", required = false),
        QrFieldSpec("description", "Description", "Keynote & Live Demo", required = false)
    )),
    EMERGENCY(25, "Emergency Info QR", QrCategory.UTILITY, listOf(
        QrFieldSpec("fullName", "Person Name", "Sam Taylor"),
        QrFieldSpec("bloodGroup", "Blood Group", "O+"),
        QrFieldSpec("allergies", "Allergies / Medical Notes", "None reported", required = false),
        QrFieldSpec("iceName", "Emergency Contact Name", "Chris Taylor"),
        QrFieldSpec("icePhone", "Emergency Contact Phone", "+1 555 0191")
    ));

    companion object {
        fun fromCode(code: Int): QrCodeType = entries.firstOrNull { it.code == code } ?: TEXT
    }
}

object QrPayloadBuilder {

    fun buildPayload(type: QrCodeType, values: Map<String, String>): Result<String> {
        // Validate required fields
        for (field in type.fields) {
            if (field.required && values[field.key].isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("${field.label} is required"))
            }
        }
        fun v(key: String) = values[key]?.trim().orEmpty()

        val payload = when (type) {
            QrCodeType.TEXT -> v("text")
            QrCodeType.PERSONAL -> buildString {
                appendLine("BEGIN:VCARD")
                appendLine("VERSION:3.0")
                appendLine("FN:${v("name")}")
                if (v("role").isNotEmpty()) appendLine("TITLE:${v("role")}")
                if (v("phone").isNotEmpty()) appendLine("TEL:${v("phone")}")
                if (v("email").isNotEmpty()) appendLine("EMAIL:${v("email")}")
                if (v("web").isNotEmpty()) appendLine("URL:${normalizeUrl(v("web"))}")
                append("END:VCARD")
            }
            QrCodeType.CONTACT -> buildString {
                val fn = listOf(v("firstName"), v("lastName")).filter { it.isNotEmpty() }.joinToString(" ")
                appendLine("BEGIN:VCARD")
                appendLine("VERSION:3.0")
                appendLine("N:${v("lastName")};${v("firstName")};;;")
                appendLine("FN:$fn")
                if (v("org").isNotEmpty()) appendLine("ORG:${v("org")}")
                if (v("title").isNotEmpty()) appendLine("TITLE:${v("title")}")
                appendLine("TEL;TYPE=CELL:${v("phone")}")
                if (v("email").isNotEmpty()) appendLine("EMAIL:${v("email")}")
                if (v("address").isNotEmpty()) appendLine("ADR:;;${v("address")};;;;")
                append("END:VCARD")
            }
            QrCodeType.MOBILE -> "tel:${v("phone").replace(" ", "")}"
            QrCodeType.EMAIL -> {
                val base = "mailto:${v("to")}"
                val params = buildList {
                    if (v("subject").isNotEmpty()) add("subject=${Uri.encode(v("subject"))}")
                    if (v("body").isNotEmpty()) add("body=${Uri.encode(v("body"))}")
                }
                if (params.isEmpty()) base else "$base?${params.joinToString("&")}"
            }
            QrCodeType.WEBSITE -> normalizeUrl(v("url"))
            QrCodeType.SOCIAL -> {
                val handle = v("handle").removePrefix("@")
                if (handle.startsWith("http://") || handle.startsWith("https://")) handle
                else when (v("platform").lowercase()) {
                    "instagram", "ig" -> "https://instagram.com/$handle"
                    "x", "twitter" -> "https://x.com/$handle"
                    "linkedin" -> "https://linkedin.com/in/$handle"
                    "github" -> "https://github.com/$handle"
                    "youtube", "yt" -> "https://youtube.com/@$handle"
                    else -> "https://$handle"
                }
            }
            QrCodeType.UPI_PAYMENT -> {
                val params = buildList {
                    add("pa=${Uri.encode(v("vpa"))}")
                    add("pn=${Uri.encode(v("name"))}")
                    if (v("amount").isNotEmpty()) add("am=${Uri.encode(v("amount"))}")
                    add("cu=INR")
                    if (v("note").isNotEmpty()) add("tn=${Uri.encode(v("note"))}")
                }
                "upi://pay?${params.joinToString("&")}"
            }
            QrCodeType.BANK_PAYMENT -> {
                val url = normalizeUrl(v("paymentUrl"))
                val extra = listOfNotNull(
                    v("beneficiary").takeIf { it.isNotEmpty() }?.let { "payee=${Uri.encode(it)}" },
                    v("reference").takeIf { it.isNotEmpty() }?.let { "ref=${Uri.encode(it)}" }
                )
                if (extra.isEmpty()) url else "$url${if ('?' in url) '&' else '?'}${extra.joinToString("&")}"
            }
            QrCodeType.WIFI -> {
                val sec = when (v("security").uppercase()) {
                    "WEP" -> "WEP"
                    "NOPASS", "NONE", "OPEN" -> "nopass"
                    else -> "WPA"
                }
                val hid = if (v("hidden").equals("true", ignoreCase = true)) "true" else "false"
                "WIFI:T:$sec;S:${escapeWifi(v("ssid"))};P:${escapeWifi(v("password"))};H:$hid;;"
            }
            QrCodeType.GPS_LOCATION -> {
                val lat = v("lat")
                val lng = v("lng")
                val lbl = v("label")
                if (lbl.isEmpty()) "geo:$lat,$lng" else "geo:$lat,$lng?q=$lat,$lng(${Uri.encode(lbl)})"
            }
            QrCodeType.GOOGLE_MAPS -> "https://maps.google.com/?q=${Uri.encode(v("query"))}"
            QrCodeType.BUSINESS_PROFILE -> buildString {
                appendLine("BEGIN:VCARD")
                appendLine("VERSION:3.0")
                appendLine("FN:${v("businessName")}")
                appendLine("ORG:${v("businessName")}")
                if (v("category").isNotEmpty()) appendLine("CATEGORIES:${v("category")}")
                appendLine("TEL;TYPE=WORK:${v("phone")}")
                if (v("email").isNotEmpty()) appendLine("EMAIL:${v("email")}")
                if (v("website").isNotEmpty()) appendLine("URL:${normalizeUrl(v("website"))}")
                if (v("hours").isNotEmpty()) appendLine("NOTE:Hours: ${v("hours")}")
                append("END:VCARD")
            }
            QrCodeType.PRODUCT -> buildString {
                append("SYQR:PRODUCT|SKU=${v("sku")}|NAME=${v("name")}|BRAND=${v("brand")}")
                if (v("price").isNotEmpty()) append("|PRICE=${v("price")}")
                if (v("url").isNotEmpty()) append("|URL=${normalizeUrl(v("url"))}")
            }
            QrCodeType.SERVICE -> buildString {
                append("SYQR:SERVICE|NAME=${v("serviceName")}|PROVIDER=${v("provider")}")
                if (v("rate").isNotEmpty()) append("|RATE=${v("rate")}")
                if (v("bookingUrl").isNotEmpty()) append("|URL=${normalizeUrl(v("bookingUrl"))}")
                if (v("contact").isNotEmpty()) append("|CONTACT=${v("contact")}")
            }
            QrCodeType.PDF, QrCodeType.IMAGE, QrCodeType.VIDEO, QrCodeType.AUDIO, QrCodeType.DOCUMENT ->
                normalizeUrl(v("url"))
            QrCodeType.MULTI_LINK -> buildString {
                appendLine("SYQR:MULTILINK|TITLE=${v("title")}")
                appendLine("1:${normalizeUrl(v("link1"))}")
                if (v("link2").isNotEmpty()) appendLine("2:${normalizeUrl(v("link2"))}")
                if (v("link3").isNotEmpty()) appendLine("3:${normalizeUrl(v("link3"))}")
            }.trimEnd()
            QrCodeType.WHATSAPP -> {
                val digits = v("phone").filter { it.isDigit() }
                val base = "https://wa.me/$digits"
                if (v("message").isEmpty()) base else "$base?text=${Uri.encode(v("message"))}"
            }
            QrCodeType.APP_DOWNLOAD -> normalizeUrl(v("storeUrl"))
            QrCodeType.EVENT -> buildString {
                appendLine("BEGIN:VCALENDAR")
                appendLine("VERSION:2.0")
                appendLine("BEGIN:VEVENT")
                appendLine("SUMMARY:${v("summary")}")
                appendLine("LOCATION:${v("location")}")
                appendLine("DTSTART:${v("start")}")
                if (v("end").isNotEmpty()) appendLine("DTEND:${v("end")}")
                if (v("description").isNotEmpty()) appendLine("DESCRIPTION:${v("description")}")
                appendLine("END:VEVENT")
                append("END:VCALENDAR")
            }
            QrCodeType.EMERGENCY -> buildString {
                appendLine("SYQR:EMERGENCY-ICE")
                appendLine("NAME:${v("fullName")}")
                appendLine("BLOOD:${v("bloodGroup")}")
                if (v("allergies").isNotEmpty()) appendLine("NOTES:${v("allergies")}")
                appendLine("ICE:${v("iceName")}")
                append("TEL:${v("icePhone")}")
            }
        }
        return Result.success(payload)
    }

    private fun normalizeUrl(raw: String): String {
        val t = raw.trim()
        return if (t.startsWith("http://", true) || t.startsWith("https://", true)) t else "https://$t"
    }

    private fun escapeWifi(s: String): String =
        s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:")
}
