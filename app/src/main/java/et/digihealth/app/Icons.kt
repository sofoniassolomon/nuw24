package et.digihealth.app

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Bed
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ToggleOn
import androidx.compose.material.icons.filled.Vaccines
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.vector.ImageVector

/** Icon names used by the server (Material icon names) -> icons in the app. Unknown names show an "info" icon. */
fun iconFor(name: String): ImageVector = when (name) {
    "home" -> Icons.Filled.Home
    "person" -> Icons.Filled.Person
    "notifications" -> Icons.Filled.Notifications
    "stethoscope" -> Icons.Filled.MedicalServices
    "event" -> Icons.Filled.Event
    "folder" -> Icons.Filled.Folder
    "science" -> Icons.Filled.Science
    "image" -> Icons.Filled.Image
    "medication" -> Icons.Filled.Medication
    "payments" -> Icons.Filled.Payments
    "home_health" -> Icons.Filled.HomeWork
    "emergency" -> Icons.Filled.Emergency
    "local_hospital" -> Icons.Filled.LocalHospital
    "dashboard" -> Icons.Filled.Dashboard
    "groups" -> Icons.Filled.Groups
    "badge" -> Icons.Filled.Badge
    "event_note" -> Icons.AutoMirrored.Filled.EventNote
    "bed" -> Icons.Filled.Bed
    "forum" -> Icons.Filled.Forum
    "swap_horiz" -> Icons.Filled.SwapHoriz
    "verified" -> Icons.Filled.Verified
    "monitor_heart" -> Icons.Filled.MonitorHeart
    "person_add" -> Icons.Filled.PersonAdd
    "warning" -> Icons.Filled.Warning
    "fact_check" -> Icons.Filled.FactCheck
    "show_chart" -> Icons.AutoMirrored.Filled.ShowChart
    "rate_review" -> Icons.Filled.RateReview
    "inventory" -> Icons.Filled.Inventory
    "qr_code_scanner" -> Icons.Filled.QrCodeScanner
    "call" -> Icons.Filled.Call
    "support_agent" -> Icons.Filled.SupportAgent
    "meeting_room" -> Icons.Filled.MeetingRoom
    "directions_walk" -> Icons.Filled.DirectionsWalk
    "list_alt" -> Icons.AutoMirrored.Filled.ListAlt
    "manage_accounts" -> Icons.Filled.ManageAccounts
    "inbox" -> Icons.Filled.Inbox
    "insights" -> Icons.Filled.Insights
    "verified_user" -> Icons.Filled.VerifiedUser
    "apartment" -> Icons.Filled.Apartment
    "vaccines" -> Icons.Filled.Vaccines
    "search" -> Icons.Filled.Search
    "local_shipping" -> Icons.Filled.LocalShipping
    "toggle_on" -> Icons.Filled.ToggleOn
    else -> Icons.Filled.Info
}

val SignOutIcon: ImageVector get() = Icons.AutoMirrored.Filled.Logout
val OfflineIcon: ImageVector get() = Icons.Filled.CloudOff
