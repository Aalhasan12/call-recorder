package com.example.callrecorder

import android.app.Application

/**
 * No global state needed yet -- kept as an explicit Application subclass
 * (declared in the manifest) so it's easy to hang future app-wide
 * initialization off of (e.g. a logging/crash-reporting setup) without
 * touching the manifest again.
 */
class CallRecorderApp : Application()
