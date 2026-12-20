package com.triple.browser.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.webkit.PermissionRequest

object PermissionHelper {

    data class ResourceMapping(
        val supportedWebResources: List<String>,
        val requiredAndroidPermissions: List<String>
    )

    fun mapRequestedResources(requestedResources: Array<String>): ResourceMapping {
        val supported = mutableListOf<String>()
        val androidPermissions = linkedSetOf<String>()

        for (resource in requestedResources) {
            when (resource) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> {
                    supported.add(resource)
                    androidPermissions.add(Manifest.permission.CAMERA)
                }
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> {
                    supported.add(resource)
                    androidPermissions.add(Manifest.permission.RECORD_AUDIO)
                }
            }
        }

        return ResourceMapping(
            supportedWebResources = supported,
            requiredAndroidPermissions = androidPermissions.toList()
        )
    }

    fun hasPermission(context: Context, permission: String): Boolean {
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    fun missingPermissions(context: Context, required: List<String>): List<String> {
        return required.filterNot { hasPermission(context, it) }
    }

    fun resourcesAllowedByPermissions(
        requestedResources: List<String>,
        context: Context
    ): List<String> {
        return requestedResources.filter { resource ->
            when (resource) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                    hasPermission(context, Manifest.permission.CAMERA)
                PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                    hasPermission(context, Manifest.permission.RECORD_AUDIO)
                else -> false
            }
        }
    }

    fun openAppSettings(context: Context): Boolean {
        return runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
    }
}
