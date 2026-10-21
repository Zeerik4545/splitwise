package com.example.splitwise.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalPharmacy
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material.icons.outlined.Work
import androidx.compose.ui.graphics.vector.ImageVector

/** Decorative icon for a category name the user made up (group or expense), picked from its words; else a generic category icon. */
internal fun iconForCustomCategory(name: String): ImageVector {
    // The earliest word that names something wins: "Chai with team" is chai, not work.
    return name.lowercase().split(' ').firstNotNullOfOrNull { word ->
        CustomCategoryIcons.firstOrNull { (keys, _) -> keys.any(word::startsWith) }?.second
    } ?: Icons.Outlined.Category
}

// ponytail: keyword match on word starts, English + common Pakistani terms; the earliest matching word wins; add rows as users' categories show gaps.
private val CustomCategoryIcons: List<Pair<List<String>, ImageVector>> = listOf(
    listOf("work", "office", "team", "job", "colleague") to Icons.Outlined.Work,
    listOf("family", "parent", "cousin", "kid", "ammi", "abbu") to Icons.Outlined.FamilyRestroom,
    listOf("coffee", "cafe", "chai") to Icons.Outlined.LocalCafe,
    listOf("food", "dinner", "lunch", "breakfast", "restaurant", "biryani") to Icons.Outlined.Restaurant,
    listOf("gift") to Icons.Outlined.CardGiftcard,
    listOf("medic", "doctor", "pharma", "hospital", "clinic") to Icons.Outlined.LocalPharmacy,
    listOf("phone", "mobile", "recharge") to Icons.Outlined.PhoneAndroid,
    listOf("electric", "bijli", "power") to Icons.Outlined.Bolt,
    listOf("bill", "utilit", "gas", "internet", "wifi") to Icons.Outlined.Receipt,
    listOf("party", "wedding", "shaadi", "birthday", "event", "eid", "celebrat") to Icons.Outlined.Celebration,
    listOf("cricket", "football", "futsal", "sport", "gym", "padel", "tennis") to Icons.Outlined.SportsCricket,
    listOf("school", "class", "uni", "college", "study", "course") to Icons.Outlined.School,
    listOf("car", "ride", "commute", "fuel", "petrol") to Icons.Outlined.DirectionsCar,
    listOf("shop", "grocer", "mart") to Icons.Outlined.ShoppingCart,
    listOf("travel", "vacation", "holiday", "tour", "hike", "hiking", "camp") to Icons.Outlined.Luggage,
    listOf("flat", "house", "hostel", "rent", "roommate") to Icons.Outlined.Home,
    listOf("movie", "cinema", "game", "gaming", "netflix") to Icons.Outlined.Movie,
)
