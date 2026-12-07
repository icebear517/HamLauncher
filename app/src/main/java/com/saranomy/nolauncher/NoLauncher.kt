package com.saranomy.nolauncher

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Surface
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.material3.TextFieldDefaults.textFieldColors
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NoLauncher : ComponentActivity() {
    companion object {
        private const val GRID_COLUMNS = 3
        private const val GRID_ROWS = 5
        private const val APPS_PER_PAGE = GRID_COLUMNS * GRID_ROWS
        private const val PREFERENCES_NAME = "ham_launcher_preferences"
        private const val HIDDEN_PACKAGES_KEY = "hidden_packages"
        private const val LAUNCHER_TITLE_KEY = "launcher_title"
        private const val APP_ORDER_KEY = "app_order"

        var self: NoLauncher? = null
        var apps by mutableStateOf(listOf<AppItem>())
        var icons = HashMap<String, ImageBitmap>()
    }

    private var queried by mutableStateOf(listOf<AppItem>())
    private var query by mutableStateOf("")
    private var currentPage by mutableIntStateOf(0)
    private var loading by mutableStateOf(false)
    private var hiddenPackages by mutableStateOf(setOf<String>())
    private var tapPagePackages by mutableStateOf(setOf<String>())
    private var editingVisibility by mutableStateOf(false)
    private var searchMode by mutableStateOf(false)
    private var launcherTitle by mutableStateOf("")
    private var launcherTitleDraft by mutableStateOf("")
    private var orderedPackages by mutableStateOf(listOf<String>())
    private val longPressHandledKeys = mutableSetOf<Int>()
    private val shortPressHandledKeys = mutableSetOf<Int>()
    private lateinit var focusManager: FocusManager

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hiddenPackages = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            .getStringSet(HIDDEN_PACKAGES_KEY, emptySet())
            ?.toSet()
            ?: emptySet()
        tapPagePackages = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            .getStringSet(
                PageTurnPreferences.TAP_PAGE_PACKAGES_KEY,
                PageTurnPreferences.DEFAULT_TAP_PAGE_PACKAGES,
            )
            ?.toSet()
            ?: PageTurnPreferences.DEFAULT_TAP_PAGE_PACKAGES
        launcherTitle = getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            .getString(LAUNCHER_TITLE_KEY, getString(R.string.app_name))
            ?: getString(R.string.app_name)
        launcherTitleDraft = launcherTitle
        orderedPackages = readAppOrder()
        setContent {
            focusManager = LocalFocusManager.current
            val pageCount = maxOf(1, (queried.size + APPS_PER_PAGE - 1) / APPS_PER_PAGE)
            LaunchedEffect(pageCount) {
                if (currentPage >= pageCount) {
                    currentPage = pageCount - 1
                }
            }
            val pageApps = queried
                .drop(currentPage * APPS_PER_PAGE)
                .take(APPS_PER_PAGE)
            NoLauncherTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (searchMode) {
                                TextField(
                                    value = query,
                                    onValueChange = {
                                        query = it.replace("\n", "")
                                        query()
                                    },
                                    placeholder = {
                                        Text(text = stringResource(id = R.string.search_by_name))
                                    },
                                    trailingIcon = {
                                        if (query.isNotEmpty()) {
                                            IconButton(onClick = {
                                                query = ""
                                                query()
                                            }) {
                                                Icon(imageVector = Icons.Default.Clear, contentDescription = null)
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    textStyle = LocalTextStyle.current.copy(
                                        fontSize = MaterialTheme.typography.titleMedium.fontSize
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp),
                                    colors = textFieldColors(
                                        containerColor = Color.White,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        disabledIndicatorColor = Color.Transparent,
                                        errorIndicatorColor = Color.Transparent
                                    )
                                )
                                IconButton(
                                    onClick = {
                                        searchMode = false
                                        query = ""
                                        query()
                                        focusManager.clearFocus()
                                    },
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            } else {
                                if (editingVisibility) {
                                    TextField(
                                        value = launcherTitleDraft,
                                        onValueChange = {
                                            launcherTitleDraft = it.replace("\n", "")
                                        },
                                        placeholder = {
                                            Text(text = stringResource(R.string.title_hint))
                                        },
                                        singleLine = true,
                                        textStyle = LocalTextStyle.current.copy(
                                            fontSize = MaterialTheme.typography.titleLarge.fontSize
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 56.dp),
                                        colors = textFieldColors(
                                            containerColor = Color.White,
                                            focusedIndicatorColor = Color.Transparent,
                                            unfocusedIndicatorColor = Color.Transparent,
                                            disabledIndicatorColor = Color.Transparent,
                                            errorIndicatorColor = Color.Transparent
                                        )
                                    )
                                } else {
                                    Text(
                                        text = launcherTitle,
                                        style = MaterialTheme.typography.headlineSmall,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(start = 8.dp)
                                    )
                                    IconButton(
                                        onClick = { searchMode = true },
                                        modifier = Modifier.size(56.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = stringResource(R.string.search_by_name),
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { toggleOrientation() },
                                modifier = Modifier.size(56.dp)
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_screen_rotation),
                                    contentDescription = stringResource(R.string.toggle_orientation),
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    try {
                                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    } catch (ignored: Exception) {
                                    }
                                },
                                modifier = Modifier.size(56.dp)
                            ) {
                                Text(
                                    text = "⌨",
                                    fontSize = 28.sp,
                                    modifier = Modifier,
                                )
                            }
                            IconButton(
                                onClick = { refreshScreen() },
                                enabled = !loading,
                                modifier = Modifier.size(56.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.refresh_screen),
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (editingVisibility) {
                                        launcherTitle = launcherTitleDraft.trim()
                                        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
                                            .edit()
                                            .putString(LAUNCHER_TITLE_KEY, launcherTitle)
                                            .apply()
                                    } else {
                                        launcherTitleDraft = launcherTitle
                                    }
                                    editingVisibility = !editingVisibility
                                    query()
                                },
                                modifier = Modifier.size(56.dp)
                            ) {
                                Icon(
                                    imageVector = if (editingVisibility) Icons.Default.Check else Icons.Default.Settings,
                                    contentDescription = stringResource(
                                        if (editingVisibility) R.string.done else R.string.settings
                                    ),
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            val rowCount = if (pageApps.isEmpty()) {
                                1
                            } else {
                                ((pageApps.size + GRID_COLUMNS - 1) / GRID_COLUMNS)
                                    .coerceAtMost(GRID_ROWS)
                            }
                            val verticalSpacing = 8.dp * (rowCount - 1)
                            val cellHeight = (maxHeight - verticalSpacing) / rowCount
                            val emptyCellCount = (rowCount * GRID_COLUMNS - pageApps.size)
                                .coerceAtLeast(0)
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(GRID_COLUMNS),
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                userScrollEnabled = false
                            ) {
                                items(
                                    items = pageApps,
                                    key = { it.packageName }
                                ) {
                                    it.Display(onClick = {
                                        if (editingVisibility) {
                                            toggleAppOrder(it.packageName)
                                        } else {
                                            try {
                                                startActivity(packageManager.getLaunchIntentForPackage(it.packageName))
                                            } catch (ignored: Exception) {
                                            }
                                        }
                                    }, onLongClick = {
                                        try {
                                            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${it.packageName}")))
                                        } catch (ignored: Exception) {
                                        }
                                    }, modifier = Modifier.height(cellHeight),
                                        showVisibilityCheck = editingVisibility,
                                        isVisible = it.packageName !in hiddenPackages,
                                        onVisibilityChange = { isVisible ->
                                            setAppHidden(it.packageName, !isVisible)
                                        },
                                        showTapPageCheck = editingVisibility,
                                        useTapPageTurn = it.packageName in tapPagePackages,
                                        onTapPageChange = { useTap ->
                                            setAppTapPage(it.packageName, useTap)
                                        },
                                        showSortNumber = editingVisibility,
                                        sortNumber = orderedPackages.indexOf(it.packageName)
                                            .takeIf { number -> number >= 0 }
                                            ?.plus(1))
                                }
                                items(count = emptyCellCount) {
                                    Spacer(modifier = Modifier.height(cellHeight))
                                }
                            }
                        }
                        if (pageCount > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { previousPage() },
                                    enabled = currentPage > 0,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp)
                                ) {
                                    Text(text = stringResource(R.string.previous_page))
                                }
                                Text(
                                    text = stringResource(R.string.page_indicator, currentPage + 1, pageCount),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.widthIn(min = 64.dp)
                                )
                                OutlinedButton(
                                    onClick = { nextPage(pageCount) },
                                    enabled = currentPage < pageCount - 1,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp)
                                ) {
                                    Text(text = stringResource(R.string.next_page))
                                }
                            }
                        }
                    }
                    if (loading) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        self = this
        load()
    }

    override fun onStop() {
        super.onStop()
        self = null
    }

    @Deprecated("This method has been deprecated in favor of using the\n      {@link OnBackPressedDispatcher} via {@link #getOnBackPressedDispatcher()}.\n      The OnBackPressedDispatcher controls how back button events are dispatched\n      to one or more {@link OnBackPressedCallback} objects.")
    override fun onBackPressed() {
        @Suppress("DEPRECATION")
        super.onBackPressed()
        query = ""
        query()
        focusManager.clearFocus()
        currentPage = 0
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (pageKeyDirection(keyCode) != null) {
            // Page only on release. The accessibility service can then use the
            // same physical key for a long-press global action without paging
            // first. Returning true also prevents Android from changing the
            // device volume while the launcher is in the foreground.
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        pageKeyDirection(keyCode)?.let { direction ->
            if (longPressHandledKeys.remove(keyCode)) {
                return true
            }
            if (shortPressHandledKeys.remove(keyCode)) {
                return true
            }
            if (direction < 0) {
                previousPage()
            } else {
                nextPage()
            }
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun pageKeyDirection(keyCode: Int): Int? {
        return when (keyCode) {
            KeyEvent.KEYCODE_F1,
            KeyEvent.KEYCODE_F3,
            KeyEvent.KEYCODE_VOLUME_UP -> -1
            KeyEvent.KEYCODE_F2,
            KeyEvent.KEYCODE_F4,
            KeyEvent.KEYCODE_VOLUME_DOWN -> 1
            else -> null
        }
    }

    fun markLongPressHandled(keyCode: Int) {
        longPressHandledKeys.add(keyCode)
    }

    fun markShortPressHandled(keyCode: Int) {
        shortPressHandledKeys.add(keyCode)
    }

    fun handleHardwareKeyShortPress(keyCode: Int) {
        pageKeyDirection(keyCode)?.let { direction ->
            if (direction < 0) {
                previousPage()
            } else {
                nextPage()
            }
        }
    }

    fun handleHardwareKeyLongPress(keyCode: Int) {
        if (keyCode == KeyEvent.KEYCODE_F1) {
            refreshScreen()
        }
    }

    private fun previousPage() {
        currentPage = (currentPage - 1).coerceAtLeast(0)
    }

    private fun nextPage(pageCount: Int = maxOf(1, (queried.size + APPS_PER_PAGE - 1) / APPS_PER_PAGE)) {
        currentPage = (currentPage + 1).coerceAtMost(pageCount - 1)
    }

    private fun setAppHidden(packageName: String, hidden: Boolean) {
        val updated = hiddenPackages.toMutableSet().apply {
            if (hidden) add(packageName) else remove(packageName)
        }
        hiddenPackages = updated
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            .edit()
            .putStringSet(HIDDEN_PACKAGES_KEY, updated)
            .apply()
        query(resetPage = false)
    }

    private fun setAppTapPage(packageName: String, enabled: Boolean) {
        val updated = tapPagePackages.toMutableSet().apply {
            if (enabled) add(packageName) else remove(packageName)
        }
        tapPagePackages = updated
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            .edit()
            .putStringSet(PageTurnPreferences.TAP_PAGE_PACKAGES_KEY, updated)
            .apply()
    }

    private fun readAppOrder(): List<String> {
        return getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            .getString(APP_ORDER_KEY, "")
            ?.split('|')
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }

    private fun toggleAppOrder(packageName: String) {
        orderedPackages = if (packageName in orderedPackages) {
            orderedPackages - packageName
        } else {
            orderedPackages + packageName
        }
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
            .edit()
            .putString(APP_ORDER_KEY, orderedPackages.joinToString("|"))
            .apply()
        query(resetPage = false)
    }

    fun load(force: Boolean = false) {
        CoroutineScope(Dispatchers.IO).launch {
            loading = true
            try {
                val temp = arrayListOf<AppItem>()
                val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    packageManager.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
                else packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                val appHashCount = apps.sumOf {
                    it.packageName.hashCode()
                }
                val resultHashCount = result.sumOf {
                    if (packageManager.getLaunchIntentForPackage(it.packageName) != null) {
                        it.packageName.hashCode()
                    } else {
                        0
                    }
                }
                if (force || appHashCount != resultHashCount || apps.isEmpty() || (query.trim().isEmpty() && queried.isEmpty())) {
                    result.forEach { info ->
                        if (packageManager.getLaunchIntentForPackage(info.packageName) != null  || info.packageName == packageName) {
                            temp.add(
                                AppItem(
                                    name = info.loadLabel(packageManager).toString(),
                                    packageName = info.packageName,
                                )
                            )
                            if (!icons.containsKey(info.packageName)) {
                                icon(info.packageName, info.loadIcon(packageManager))
                            }
                        }
                    }
                    temp.sort()
                    apps = temp.toList()
                    query()
                }
            } catch (ignored: Exception) {
            }
            loading = false
        }
    }

    private fun refreshScreen() {
        query(resetPage = false)
        load(force = true)

        // Bookspad performs a real E-Ink refresh when Quick Settings is
        // opened and dismissed. Fall back to a normal redraw if the optional
        // accessibility service is not enabled.
        if (!KeyRemapAccessibilityService.refreshBookspadScreen()) {
            window.decorView.invalidate()
            window.decorView.postDelayed({
                if (!isFinishing && !isDestroyed) {
                    window.decorView.invalidate()
                }
            }, 100L)
        }
    }

    private fun toggleOrientation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            !Settings.System.canWrite(this)
        ) {
            Toast.makeText(
                this,
                getString(R.string.orientation_permission_required),
                Toast.LENGTH_LONG
            ).show()
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (ignored: Exception) {
            }
            return
        }

        val currentRotation = Settings.System.getInt(
            contentResolver,
            Settings.System.USER_ROTATION,
            Surface.ROTATION_0
        )
        // Only toggle between the two Bookspad values 270° and 0°. If the
        // device starts in another state, normalize it to 270° first.
        val targetRotation = when (currentRotation) {
            Surface.ROTATION_270 -> Surface.ROTATION_0
            Surface.ROTATION_0 -> Surface.ROTATION_270
            else -> Surface.ROTATION_270
        }
        try {
            Settings.System.putInt(
                contentResolver,
                Settings.System.USER_ROTATION,
                targetRotation
            )
            // Disable sensor rotation so every app follows the selected
            // fixed orientation.
            Settings.System.putInt(
                contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                0
            )
            // Do not keep a launcher-only orientation lock; let this Activity
            // follow the same global display rotation as every other app.
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } catch (ignored: SecurityException) {
            Toast.makeText(
                this,
                getString(R.string.orientation_permission_required),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun query(resetPage: Boolean = true) {
        val temp = arrayListOf<AppItem>()
        val matchQuery = query.trim()
        val sourceApps = if (editingVisibility) {
            apps
        } else {
            apps.filterNot { it.packageName in hiddenPackages }
        }
        val sortedApps = sourceApps.sortedWith(
            compareBy<AppItem> {
                val index = orderedPackages.indexOf(it.packageName)
                if (index >= 0) index else Int.MAX_VALUE
            }.thenBy { it.name.lowercase() }
        )
        queried = if (matchQuery.isEmpty()) {
            sortedApps
        } else {
            sortedApps.forEach {
                if (it.name.contains(matchQuery, true)) {
                    temp.add(it)
                }
            }
            temp.sort()
            temp
        }
        if (resetPage) {
            currentPage = 0
        }
    }

    private fun icon(packageName: String, drawable: Drawable) {
        val bitmap = Bitmap.createBitmap(
            if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 1,
            if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 1,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        drawable.apply {
            setBounds(0, 0, canvas.width, canvas.height)
            draw(canvas)
        }
        icons[packageName] = bitmap.asImageBitmap()
    }
}
