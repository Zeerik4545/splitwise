package com.example.splitwise.data.sync

import kotlinx.coroutines.flow.StateFlow

/**
 * Whether the device has a network with internet access: ConnectivityManager's default-network callback on
 * Android (built from a Context), NWPathMonitor on iOS. App-lifetime: created once in the composition root and
 * never unregistered. Tests use a MutableStateFlow in its place.
 */
expect class ConnectivityMonitor {
    val isOnline: StateFlow<Boolean>
}
