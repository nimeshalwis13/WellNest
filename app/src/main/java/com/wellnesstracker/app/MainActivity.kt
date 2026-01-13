package com.wellnesstracker.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.wellnesstracker.app.data.models.UserMetrics
import com.wellnesstracker.app.data.repository.SharedPreferencesManager
import com.wellnesstracker.app.receivers.HydrationAlarmScheduler
import com.wellnesstracker.app.ui.auth.LoginActivity
import com.wellnesstracker.app.ui.fragments.HabitsFragment
import com.wellnesstracker.app.ui.fragments.HydrationFragment
import com.wellnesstracker.app.ui.fragments.MoodFragment
import com.wellnesstracker.app.ui.fragments.SettingsFragment
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : AppCompatActivity() {

    private lateinit var bottomNavigation: BottomNavigationView
    private lateinit var prefsManager: SharedPreferencesManager

    // Permission request code
    private val PERMISSION_REQUEST_CODE = 1001

    // Track current fragment to maintain state during orientation change
    private var currentFragmentTag: String = "habits"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        android.util.Log.d("MainActivity", "onCreate called, savedInstanceState: ${savedInstanceState != null}")

        // Check if user is logged in
        prefsManager = SharedPreferencesManager.getInstance(this)
        if (!prefsManager.isUserLoggedIn()) {
            // Redirect to login screen
            val loginIntent = Intent(this, LoginActivity::class.java)
            startActivity(loginIntent)
            finish()
            return
        }

        // Initialize default metrics if they don't exist
        initializeDefaultMetrics()

        setContentView(R.layout.activity_main)

        // Initialize bottom navigation
        bottomNavigation = findViewById(R.id.bottom_navigation)
        setupBottomNavigation()

        // Set up window insets for proper layout handling
        setupWindowInsets()

        // Handle intent extras first
        val hasIntentExtras = handleIntentIfNeeded(intent)

        // Restore saved state or load default fragment
        if (savedInstanceState != null) {
            currentFragmentTag = savedInstanceState.getString("current_fragment", "habits")
            android.util.Log.d("MainActivity", "Restoring fragment: $currentFragmentTag")
            // Restore the selected navigation item without loading fragment
            // Fragment is automatically restored by FragmentManager
            val selectedItemId = when (currentFragmentTag) {
                "habits" -> R.id.nav_habits
                "mood" -> R.id.nav_mood
                "hydration" -> R.id.nav_hydration
                "settings" -> R.id.nav_settings
                else -> R.id.nav_habits
            }
            bottomNavigation.selectedItemId = selectedItemId
        } else if (!hasIntentExtras) {
            // Load default fragment only if this is a fresh start and no intent extras
            android.util.Log.d("MainActivity", "Loading default HabitsFragment")
            currentFragmentTag = "habits"
            loadFragment(HabitsFragment(), "habits")
        }
    }

    private fun initializeDefaultMetrics() {
        // Check if metrics already exist
        val currentMetrics = prefsManager.getUserMetrics()

        // If all values are zero, initialize with default values
        if (currentMetrics.calories == 0f && currentMetrics.heartRate == 0 &&
            currentMetrics.weight == 0f && currentMetrics.steps == 0) {

            val defaultMetrics = UserMetrics(
                calories = 620.68f,
                heartRate = 72,
                weight = 89.5f,
                steps = 5423
            )

            prefsManager.saveUserMetrics(defaultMetrics)
        }
    }

    private fun handleIntentIfNeeded(intent: Intent): Boolean {
        return when {
            intent.getBooleanExtra("open_hydration", false) -> {
                bottomNavigation.selectedItemId = R.id.nav_hydration
                loadFragment(HydrationFragment(), "hydration")

                // Handle quick add water from notification
                if (intent.getBooleanExtra("quick_add_water", false)) {
                    val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
                    val intake = com.wellnesstracker.app.data.models.HydrationIntake(
                        date = today,
                        amountMl = 250,
                        timestamp = java.util.Date()
                    )
                    prefsManager.addHydrationIntake(intake)

                    android.widget.Toast.makeText(
                        this,
                        "Added 250ml of water",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
                true
            }
            else -> false
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntentIfNeeded(intent)
    }

    override fun onResume() {
        super.onResume()
        // Check and request notification permissions
        checkAndRequestNotificationPermission()

        // Check and request exact alarm permissions
        checkAndRequestExactAlarmPermission()
    }

    override fun onPause() {
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("current_fragment", currentFragmentTag)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // If we're on the habits fragment, exit the app
        if (currentFragmentTag == "habits") {
            super.onBackPressed()
        } else {
            // Otherwise, navigate back to habits
            bottomNavigation.selectedItemId = R.id.nav_habits
            loadFragment(HabitsFragment(), "habits")
        }
    }

    private fun setupBottomNavigation() {
        bottomNavigation.setOnItemSelectedListener { item ->
            android.util.Log.d("MainActivity", "Navigation item clicked: ${item.itemId}")
            val result = when (item.itemId) {
                R.id.nav_habits -> {
                    android.util.Log.d("MainActivity", "Loading HabitsFragment")
                    loadFragment(HabitsFragment(), "habits")
                    true
                }
                R.id.nav_mood -> {
                    android.util.Log.d("MainActivity", "Loading MoodFragment")
                    loadFragment(MoodFragment(), "mood")
                    true
                }
                R.id.nav_hydration -> {
                    android.util.Log.d("MainActivity", "Loading HydrationFragment")
                    loadFragment(HydrationFragment(), "hydration")
                    true
                }
                R.id.nav_settings -> {
                    android.util.Log.d("MainActivity", "Loading SettingsFragment")
                    loadFragment(SettingsFragment(), "settings")
                    true
                }
                else -> {
                    android.util.Log.e("MainActivity", "Unknown navigation item: ${item.itemId}")
                    false
                }
            }
            android.util.Log.d("MainActivity", "Navigation result: $result")
            result
        }

        // Set the default selected item if not restored from saved state
        if (currentFragmentTag == "habits") {
            bottomNavigation.selectedItemId = R.id.nav_habits
        }
    }

    private fun setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    private fun loadFragment(fragment: Fragment, tag: String = "habits") {
        android.util.Log.d("MainActivity", "loadFragment called with tag: $tag, fragment: ${fragment.javaClass.simpleName}")
        currentFragmentTag = tag
        supportFragmentManager.beginTransaction()
            .replace(R.id.nav_host_fragment, fragment, tag)
            .commit()
        android.util.Log.d("MainActivity", "Fragment transaction committed")
    }

    private fun checkAndRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                // Show explanation dialog before requesting permission
                androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Notification Permission Required")
                    .setMessage("WellnesMate needs notification permission to send you hydration reminders. Please grant this permission to receive timely reminders.")
                    .setPositiveButton("Grant Permission") { _, _ ->
                        ActivityCompat.requestPermissions(
                            this,
                            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                            PERMISSION_REQUEST_CODE
                        )
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }

    private fun checkAndRequestExactAlarmPermission() {
        // Only check on Android 12+ (API 31)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!HydrationAlarmScheduler.canScheduleExactAlarms(this)) {
                // Show explanation dialog before requesting permission
                androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Exact Alarm Permission Required")
                    .setMessage("WellnesMate needs permission to schedule exact alarms for precise hydration reminders. Please grant this permission to receive timely reminders.")
                    .setPositiveButton("Grant Permission") { _, _ ->
                        HydrationAlarmScheduler.requestExactAlarmPermission(this)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            PERMISSION_REQUEST_CODE -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    android.widget.Toast.makeText(
                        this,
                        "Notification permission granted. You'll now receive hydration reminders!",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                } else {
                    // Show explanation why permission is needed
                    androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Permission Required")
                        .setMessage("Without notification permission, you won't receive hydration reminders. You can enable this permission later in Settings > Apps > WellnesMate > Permissions.")
                        .setPositiveButton("Open Settings") { _, _ ->
                            val intent = android.content.Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                            )
                            val uri = android.net.Uri.fromParts("package", packageName, null)
                            intent.data = uri
                            startActivity(intent)
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            }
        }
    }

    // Method to update the toolbar title from fragments (no longer needed)
    /*
    fun updateToolbarTitle(title: String) {
        findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar)?.title = title
    }
    */

}
package com.wellnesstracker.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.wellnesstracker.app.data.models.UserMetrics
import com.wellnesstracker.app.data.repository.SharedPreferencesManager
import com.wellnesstracker.app.receivers.HydrationAlarmScheduler
import com.wellnesstracker.app.ui.auth.LoginActivity
import com.wellnesstracker.app.ui.fragments.HabitsFragment
import com.wellnesstracker.app.ui.fragments.HydrationFragment
import com.wellnesstracker.app.ui.fragments.MoodFragment
import com.wellnesstracker.app.ui.fragments.SettingsFragment
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : AppCompatActivity() {
    
    private lateinit var bottomNavigation: BottomNavigationView
    private lateinit var prefsManager: SharedPreferencesManager
    
    // Permission request code
    private val PERMISSION_REQUEST_CODE = 1001
    
    // Track current fragment to maintain state during orientation change
    private var currentFragmentTag: String = "habits"
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        android.util.Log.d("MainActivity", "onCreate called, savedInstanceState: ${savedInstanceState != null}")
        
        // Check if user is logged in
        prefsManager = SharedPreferencesManager.getInstance(this)
        if (!prefsManager.isUserLoggedIn()) {
            // Redirect to login screen
            val intent = Intent(this, LoginActivity::class.java)
            startActivity(intent)
            finish()
            return
        }
        
        // Initialize default metrics if they don't exist
        initializeDefaultMetrics()
        
        setContentView(R.layout.activity_main)
        
        // Initialize bottom navigation
        bottomNavigation = findViewById(R.id.bottom_navigation)
        setupBottomNavigation()
        
        // Set up window insets for proper layout handling
        setupWindowInsets()
        
        // Handle intent extras first
        val hasIntentExtras = handleIntentIfNeeded(intent)
        
        // Restore saved state or load default fragment
        if (savedInstanceState != null) {
            currentFragmentTag = savedInstanceState.getString("current_fragment", "habits")
            android.util.Log.d("MainActivity", "Restoring fragment: $currentFragmentTag")
            // Restore the selected navigation item without loading fragment
            // Fragment is automatically restored by FragmentManager
            val selectedItemId = when (currentFragmentTag) {
                "habits" -> R.id.nav_habits
                "mood" -> R.id.nav_mood
                "hydration" -> R.id.nav_hydration
                "settings" -> R.id.nav_settings
                else -> R.id.nav_habits
            }
            bottomNavigation.selectedItemId = selectedItemId
        } else if (!hasIntentExtras) {
            // Load default fragment only if this is a fresh start and no intent extras
            android.util.Log.d("MainActivity", "Loading default HabitsFragment")
            currentFragmentTag = "habits"
            loadFragment(HabitsFragment(), "habits")
        }
    }
    
    private fun initializeDefaultMetrics() {
        // Check if metrics already exist
        val currentMetrics = prefsManager.getUserMetrics()
        
        // If all values are zero, initialize with default values
        if (currentMetrics.calories == 0f && currentMetrics.heartRate == 0 && 
            currentMetrics.weight == 0f && currentMetrics.steps == 0) {
            
            val defaultMetrics = UserMetrics(
                calories = 620.68f,
                heartRate = 72,
                weight = 89.5f,
                steps = 5423
            )
            
            prefsManager.saveUserMetrics(defaultMetrics)
        }
    }
    
    private fun handleIntentIfNeeded(intent: Intent): Boolean {
        return when {
            intent.getBooleanExtra("open_hydration", false) -> {
                bottomNavigation.selectedItemId = R.id.nav_hydration
                loadFragment(HydrationFragment(), "hydration")
                
                // Handle quick add water from notification
                if (intent.getBooleanExtra("quick_add_water", false)) {
                    val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
                    val intake = com.wellnesstracker.app.data.models.HydrationIntake(
                        date = today,
                        amountMl = 250,
                        timestamp = java.util.Date()
                    )
                    prefsManager.addHydrationIntake(intake)
                    
                    android.widget.Toast.makeText(
                        this,
                        "Added 250ml of water",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
                true
            }
            else -> false
        }
    }
    
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntentIfNeeded(intent)
    }
    
    override fun onResume() {
        super.onResume()
        // Check and request notification permissions
        checkAndRequestNotificationPermission()
        
        // Check and request exact alarm permissions
        checkAndRequestExactAlarmPermission()
    }
    override fun onPause() {
        super.onPause()
    }
    
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("current_fragment", currentFragmentTag)
    }
    
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // If we're on the habits fragment, exit the app
        if (currentFragmentTag == "habits") {
            super.onBackPressed()
        } else {
            // Otherwise, navigate back to habits
            bottomNavigation.selectedItemId = R.id.nav_habits
            loadFragment(HabitsFragment(), "habits")
        }
    }
    
    private fun setupBottomNavigation() {
        bottomNavigation.setOnItemSelectedListener { item ->
            android.util.Log.d("MainActivity", "Navigation item clicked: ${item.itemId}")
            val result = when (item.itemId) {
                R.id.nav_habits -> {
                    android.util.Log.d("MainActivity", "Loading HabitsFragment")
                    loadFragment(HabitsFragment(), "habits")
                    true
                }
                R.id.nav_mood -> {
                    android.util.Log.d("MainActivity", "Loading MoodFragment")
                    loadFragment(MoodFragment(), "mood")
                    true
                }
                R.id.nav_hydration -> {
                    android.util.Log.d("MainActivity", "Loading HydrationFragment")
                    loadFragment(HydrationFragment(), "hydration")
                    true
                }
                R.id.nav_settings -> {
                    android.util.Log.d("MainActivity", "Loading SettingsFragment")
                    loadFragment(SettingsFragment(), "settings")
                    true
                }
                else -> {
                    android.util.Log.e("MainActivity", "Unknown navigation item: ${item.itemId}")
                    false
                }
            }
            android.util.Log.d("MainActivity", "Navigation result: $result")
            result
        }
        
        // Set the default selected item if not restored from saved state
        if (currentFragmentTag == "habits") {
            bottomNavigation.selectedItemId = R.id.nav_habits
        }
    }
    
    private fun setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }
    
    private fun loadFragment(fragment: Fragment, tag: String = "habits") {
        android.util.Log.d("MainActivity", "loadFragment called with tag: $tag, fragment: ${fragment.javaClass.simpleName}")
        currentFragmentTag = tag
        supportFragmentManager.beginTransaction()
            .replace(R.id.nav_host_fragment, fragment, tag)
            .commit()
        android.util.Log.d("MainActivity", "Fragment transaction committed")
    }
    
    private fun checkAndRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                // Show explanation dialog before requesting permission
                androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Notification Permission Required")
                    .setMessage("WellnesMate needs notification permission to send you hydration reminders. Please grant this permission to receive timely reminders.")
                    .setPositiveButton("Grant Permission") { _, _ ->
                        ActivityCompat.requestPermissions(
                            this,
                            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                            PERMISSION_REQUEST_CODE
                        )
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }
    
    private fun checkAndRequestExactAlarmPermission() {
        // Only check on Android 12+ (API 31)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!HydrationAlarmScheduler.canScheduleExactAlarms(this)) {
                // Show explanation dialog before requesting permission
                androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Exact Alarm Permission Required")
                    .setMessage("WellnesMate needs permission to schedule exact alarms for precise hydration reminders. Please grant this permission to receive timely reminders.")
                    .setPositiveButton("Grant Permission") { _, _ ->
                        HydrationAlarmScheduler.requestExactAlarmPermission(this)
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }
    
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            PERMISSION_REQUEST_CODE -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    android.widget.Toast.makeText(
                        this,
                        "Notification permission granted. You'll now receive hydration reminders!",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                } else {
                    // Show explanation why permission is needed
                    androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Permission Required")
                        .setMessage("Without notification permission, you won't receive hydration reminders. You can enable this permission later in Settings > Apps > WellnesMate > Permissions.")
                        .setPositiveButton("Open Settings") { _, _ ->
                            val intent = android.content.Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                            )
                            val uri = android.net.Uri.fromParts("package", packageName, null)
                            intent.data = uri
                            startActivity(intent)
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            }
        }
    }
    
    // Method to update the toolbar title from fragments (no longer needed)
    /*
    fun updateToolbarTitle(title: String) {
        findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar)?.title = title
    }
    */
}
