package com.hawwwran.photosonthisday.data

import android.content.Context

/** The one `FileProvider` authority, as the manifest declares it: `${applicationId}.fileprovider`. */
fun fileProviderAuthority(context: Context): String = "${context.packageName}.fileprovider"

/**
 * The cache directory `res/xml/file_paths.xml` exposes to the share sheet. Everything a share
 * hands out is written here and nowhere else, and [MediaSharer] sweeps it hourly.
 */
const val SHARE_CACHE_DIR = "shared"
