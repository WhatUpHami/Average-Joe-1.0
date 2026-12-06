package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.HoneyAmber
import com.example.ui.theme.OceanBgCard
import com.example.ui.theme.OceanBgInput
import com.example.ui.theme.SeafoamCyan
import com.example.ui.theme.SlateTextSecondary
import com.example.ui.theme.SnowTextPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

@Composable
fun AppApkDownloadCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isDownloading by remember { mutableStateOf(false) }
    var downloadStatus by remember { mutableStateOf("Ready to download real executable APK to your chosen folder") }
    var lastSavedUri by remember { mutableStateOf<Uri?>(null) }
    var lastSavedPath by remember { mutableStateOf<String?>(null) }

    val currentVersion = BuildConfig.VERSION_NAME
    val defaultApkFileName = "AverageJoeTrading-v$currentVersion.apk"

    // Storage Access Framework launcher: prompts user to pick destination directory and filename
    val saveApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { destinationUri: Uri? ->
        if (destinationUri == null) {
            downloadStatus = "Download cancelled by user"
            return@rememberLauncherForActivityResult
        }

        isDownloading = true
        downloadStatus = "Writing executable APK binary to selected location..."

        coroutineScope.launch(Dispatchers.IO) {
            try {
                // Primary source: installed executable APK package directory
                val sourceApk = File(context.applicationInfo.sourceDir).takeIf { it.exists() && it.canRead() }
                    ?: File(context.packageCodePath).takeIf { it.exists() && it.canRead() }
                    ?: throw IllegalStateException("Device package executable APK source not accessible directly")

                val totalLength = sourceApk.length()

                // Validate executable binary header (standard APK/ZIP magic header: 0x50, 0x4B, 0x03, 0x04)
                FileInputStream(sourceApk).use { testIn ->
                    val header = ByteArray(4)
                    val readBytes = testIn.read(header)
                    val isZipApk = readBytes == 4 &&
                        header[0] == 0x50.toByte() &&
                        header[1] == 0x4B.toByte() &&
                        header[2] == 0x03.toByte() &&
                        header[3] == 0x04.toByte()
                    if (!isZipApk) {
                        throw IllegalStateException("Source file is not a valid executable Android APK package")
                    }
                }

                // Copy real executable binary bytes into the user's selected URI
                context.contentResolver.openOutputStream(destinationUri)?.use { outputStream ->
                    sourceApk.inputStream().use { inputStream ->
                        val buffer = ByteArray(64 * 1024)
                        var bytesRead: Int
                        var written = 0L
                        while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                            outputStream.write(buffer, 0, bytesRead)
                            written += bytesRead
                        }
                        outputStream.flush()
                    }
                }

                val sizeMb = "%.1f".format(totalLength.toDouble() / (1024.0 * 1024.0))

                withContext(Dispatchers.Main) {
                    lastSavedUri = destinationUri
                    lastSavedPath = destinationUri.path ?: defaultApkFileName
                    downloadStatus = "Executable APK saved ($sizeMb MB) to selected location!"
                    Toast.makeText(
                        context,
                        "Executable APK ($sizeMb MB) downloaded successfully to selected folder!",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    downloadStatus = "Failed to write APK: ${e.localizedMessage ?: "Unknown error"}"
                    Toast.makeText(
                        context,
                        "Download failed: ${e.localizedMessage}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } finally {
                withContext(Dispatchers.Main) {
                    isDownloading = false
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = OceanBgCard,
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, EmeraldGreen.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
            .testTag("app_apk_download_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.Android,
                    contentDescription = "Android App APK",
                    tint = EmeraldGreen,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "EXECUTABLE APK DOWNLOADER & INSTALLER",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldGreen,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Choose your destination folder to download the real installable APK",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // File Info Box
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = OceanBgInput,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Package: AlphaNode v$currentVersion",
                            style = MaterialTheme.typography.labelSmall,
                            color = SnowTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Verified Executable Binary",
                                tint = EmeraldGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Verified Executable Binary (.apk)",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldGreen,
                                fontSize = 10.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Format: Signed Android Application Package with classes.dex & manifest",
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateTextSecondary,
                        fontSize = 11.sp
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = downloadStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (downloadStatus.startsWith("Failed")) CoralRed else SeafoamCyan
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Action: Asks user where they want to download the APK (Opens Folder Picker)
            DeskActionButton(
                label = if (isDownloading) "WRITING EXECUTABLE APK..." else "CHOOSE WHERE TO DOWNLOAD APK (PICK FOLDER)",
                bgColor = EmeraldGreen,
                textColor = Color(0xFF04141C),
                onClick = {
                    if (isDownloading) return@DeskActionButton
                    // Launch Android Storage Access Framework CreateDocument picker
                    saveApkLauncher.launch(defaultApkFileName)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("choose_folder_and_download_apk_button")
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Secondary Actions Row: Direct Install / Open & Share Executable APK
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Direct Install / Execute APK
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SeafoamCyan.copy(alpha = 0.15f))
                        .border(1.dp, SeafoamCyan.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .clickable {
                            if (isDownloading) return@clickable
                            isDownloading = true
                            downloadStatus = "Preparing APK for direct device installation..."

                            coroutineScope.launch(Dispatchers.IO) {
                                try {
                                    val sourceApk = File(context.applicationInfo.sourceDir).takeIf { it.exists() && it.canRead() }
                                        ?: File(context.packageCodePath).takeIf { it.exists() && it.canRead() }
                                        ?: throw IllegalStateException("Installed APK binary is not accessible")

                                    val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                                    val exportFile = File(downloadsDir, defaultApkFileName)
                                    sourceApk.copyTo(exportFile, overwrite = true)

                                    val apkUri: Uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        exportFile
                                    )
                                    val installIntent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(apkUri, "application/vnd.android.package-archive")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }

                                    withContext(Dispatchers.Main) {
                                        val sizeMb = "%.1f".format(exportFile.length().toDouble() / (1024.0 * 1024.0))
                                        downloadStatus = "Launching Android package installer ($sizeMb MB)..."
                                        context.startActivity(installIntent)
                                    }
                                } catch (e: Exception) {
                                    withContext(Dispatchers.Main) {
                                        downloadStatus = "Install failed: ${e.localizedMessage}"
                                        Toast.makeText(context, "Install failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                    }
                                } finally {
                                    withContext(Dispatchers.Main) {
                                        isDownloading = false
                                    }
                                }
                            }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Android,
                            contentDescription = "Install APK",
                            tint = SeafoamCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "INSTALL APK NOW",
                            style = MaterialTheme.typography.labelSmall,
                            color = SeafoamCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Share Executable APK File
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(HoneyAmber.copy(alpha = 0.15f))
                        .border(1.dp, HoneyAmber.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .clickable {
                            if (isDownloading) return@clickable
                            coroutineScope.launch(Dispatchers.IO) {
                                try {
                                    val sourceApk = File(context.applicationInfo.sourceDir).takeIf { it.exists() && it.canRead() }
                                        ?: File(context.packageCodePath).takeIf { it.exists() && it.canRead() }
                                        ?: throw IllegalStateException("Installed APK binary is not accessible")

                                    val exportFile = File(context.cacheDir, defaultApkFileName)
                                    sourceApk.copyTo(exportFile, overwrite = true)

                                    val apkUri: Uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        exportFile
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/vnd.android.package-archive"
                                        putExtra(Intent.EXTRA_STREAM, apkUri)
                                        putExtra(Intent.EXTRA_SUBJECT, "AlphaNode Trading App Executable APK v$currentVersion")
                                        putExtra(Intent.EXTRA_TEXT, "Here is the executable signed APK installer for AlphaNode Trading v$currentVersion.")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }

                                    withContext(Dispatchers.Main) {
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Executable APK file via"))
                                    }
                                } catch (e: Exception) {
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(context, "Share failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Share Executable APK",
                            tint = HoneyAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "SHARE APK FILE",
                            style = MaterialTheme.typography.labelSmall,
                            color = HoneyAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
