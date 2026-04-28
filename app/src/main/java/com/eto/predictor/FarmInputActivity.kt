package com.eto.predictor

import android.Manifest
import android.app.DatePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.content.edit
import com.google.android.gms.location.LocationServices
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.util.*

class FarmInputActivity : AppCompatActivity() {

    private lateinit var spDistrict: Spinner
    private lateinit var spCrop: Spinner
    private lateinit var spVariety: Spinner
    private lateinit var spIrrigation: Spinner
    private lateinit var layoutDynamic: LinearLayout
    private lateinit var btnSubmit: Button
    private lateinit var btnReset: Button

    private lateinit var etDate: TextInputEditText
    private lateinit var radioRain: RadioGroup
    private lateinit var layoutRainfall: TextInputLayout
    private lateinit var etRainfall: TextInputEditText

    private var mode = "manual"
    private val LOCATION_PERMISSION_REQUEST = 2001

    override fun onCreate(savedInstanceState: Bundle?) {

        val prefs = getSharedPreferences("eto_prefs", MODE_PRIVATE)
        val isDark = prefs.getBoolean("is_dark", false)
        AppCompatDelegate.setDefaultNightMode(
            if (isDark) AppCompatDelegate.MODE_NIGHT_YES
            else AppCompatDelegate.MODE_NIGHT_NO
        )

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_farm_input)

        mode = intent.getStringExtra("mode") ?: "manual"

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        toolbar.setNavigationOnClickListener { finish() }

        spDistrict = findViewById(R.id.spDistrict)
        spCrop = findViewById(R.id.spCrop)
        spVariety = findViewById(R.id.spVariety)
        spIrrigation = findViewById(R.id.spIrrigation)
        layoutDynamic = findViewById(R.id.layoutDynamic)
        btnSubmit = findViewById(R.id.btnSubmit)
        btnReset = findViewById(R.id.btnReset)

        etDate = findViewById(R.id.etDate)
        radioRain = findViewById(R.id.radioRain)
        layoutRainfall = findViewById(R.id.layoutRainfall)
        etRainfall = findViewById(R.id.etRainfall)

        setupSpinners()
        setupIrrigationLogic()
        handleMode()
        setupDatePicker()
        setupRainfallLogic()

        // ✅ AUTO DISTRICT FOR GPS MODE
        if (mode == "auto") {
            fetchDistrictFromLocation()
        }

        btnSubmit.setOnClickListener {

            if (spDistrict.selectedItemPosition == 0) {
                showToast("Please select District")
                return@setOnClickListener
            }

            if (spCrop.selectedItemPosition == 0) {
                showToast("Please select Crop")
                return@setOnClickListener
            }

            if (spVariety.selectedItemPosition == 0) {
                showToast("Please select Variety")
                return@setOnClickListener
            }

            if (etDate.text.isNullOrEmpty()) {
                showToast("Please select Date")
                return@setOnClickListener
            }

            if (radioRain.checkedRadioButtonId == -1) {
                showToast("Please select Rainfall option")
                return@setOnClickListener
            }

            if (radioRain.checkedRadioButtonId == R.id.radioYes &&
                etRainfall.text.isNullOrEmpty()) {
                showToast("Enter rainfall amount")
                return@setOnClickListener
            }

            if (spIrrigation.selectedItemPosition == 0) {
                showToast("Select irrigation type")
                return@setOnClickListener
            }

            if (mode == "auto") {

                startActivity(Intent(this, PredictActivity::class.java).apply {
                    putExtra("mode", "auto")
                    putStringArrayListExtra(
                        "selected_params",
                        arrayListOf(
                            "n (Sunshine hrs)",
                            "Tmax (°C)",
                            "Tmin (°C)",
                            "RHmax",
                            "RHmin",
                            "u (Windspeed m/s)"
                        )
                    )
                })

            } else {

                startActivity(Intent(this, ParameterSelectActivity::class.java).apply {
                    putExtra("mode", "manual")
                })
            }
        }

        btnReset.setOnClickListener {
            recreate()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_theme_toggle, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_theme) {
            val prefs = getSharedPreferences("eto_prefs", MODE_PRIVATE)
            val isDark = !prefs.getBoolean("is_dark", false)
            prefs.edit().putBoolean("is_dark", isDark).apply()

            AppCompatDelegate.setDefaultNightMode(
                if (isDark) AppCompatDelegate.MODE_NIGHT_YES
                else AppCompatDelegate.MODE_NIGHT_NO
            )
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private fun handleMode() {
        spDistrict.visibility = View.VISIBLE
    }

    private fun fetchDistrictFromLocation() {

        val locationManager = getSystemService(LOCATION_SERVICE) as LocationManager

        val gpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        val networkEnabled = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)

        if (!gpsEnabled && !networkEnabled) {
            showToast("Enable location to auto-detect district")
            return
        }

        val permission = ActivityCompat.checkSelfPermission(
            this, Manifest.permission.ACCESS_FINE_LOCATION
        )

        if (permission != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                LOCATION_PERMISSION_REQUEST
            )
            return
        }

        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {

                val geocoder = Geocoder(this, Locale.getDefault())
                val addresses = geocoder.getFromLocation(
                    location.latitude,
                    location.longitude,
                    1
                )

                if (!addresses.isNullOrEmpty()) {
                    val address = addresses[0]

                    val district = when {
                        !address.locality.isNullOrEmpty() -> address.locality   // ✅ BEST (city/district)
                        !address.subAdminArea.isNullOrEmpty() -> address.subAdminArea
                        !address.adminArea.isNullOrEmpty() -> address.adminArea
                        else -> ""
                    }
                    autoSelectDistrict(district)
                }

            } else {
                showToast("Unable to detect location")
            }
        }
    }

    private fun autoSelectDistrict(districtName: String) {

        for (i in 0 until spDistrict.count) {

            val item = spDistrict.getItemAtPosition(i).toString()

            if (districtName.contains(item, ignoreCase = true)) {
                spDistrict.setSelection(i)
                showToast("Detected district: $districtName")
                return
            }
        }

        showToast("Detected: $districtName (not in list)")
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == LOCATION_PERMISSION_REQUEST &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            fetchDistrictFromLocation()
        }
    }

    private fun setupDatePicker() {
        etDate.setOnClickListener {
            val cal = Calendar.getInstance()
            DatePickerDialog(
                this,
                { _, y, m, d ->
                    etDate.setText(String.format("%02d-%02d-%04d", d, m + 1, y))
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }
    }

    private fun setupRainfallLogic() {
        radioRain.setOnCheckedChangeListener { _, id ->
            if (id == R.id.radioYes) {
                layoutRainfall.visibility = View.VISIBLE
            } else {
                layoutRainfall.visibility = View.GONE
                etRainfall.setText("")
            }
        }
    }

    private fun setupSpinners() {

        val districtList = listOf("Select District", "Ludhiana")

        val cropList = listOf("Select Crop", "Wheat")
        val varietyList = listOf("Select Variety", "PBW-621", "PDW-314", "HD-2967")
        val irrigationList = listOf("Select Irrigation Type", "Border", "Sprinkler", "Drip")

        spDistrict.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, districtList)
        spCrop.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, cropList)
        spVariety.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, varietyList)
        spIrrigation.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, irrigationList)

        spDistrict.setSelection(0)
        spCrop.setSelection(0)
        spVariety.setSelection(0)
        spIrrigation.setSelection(0)
    }

    private fun setupIrrigationLogic() {
        spIrrigation.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {

                override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {

                    layoutDynamic.removeAllViews()

                    when (position) {

                        1 -> {
                            addField("Net cropped area (ha)")
                            addField("Depth of irrigation (mm)")
                            addField("Container volume (liters)")
                            addField("Pumping time (minutes)")
                        }

                        2 -> {
                            addField("Net cropped area (ha)")
                            addField("Discharge rate (lph)")
                            addField("Spacing lateral (m)")
                            addField("Spacing submain (m)")
                            addField("Length submain (m)")
                        }

                        3 -> {
                            addField("Net cropped area (ha)")
                            addField("Emitter discharge (lph)")
                            addField("Spacing lateral (m)")
                            addField("Spacing submain (m)")
                            addField("Length submain (m)")
                            addField("Wetting %")
                            addField("Length laterals (m)")
                            addField("Length submain (m)")
                        }
                    }
                }

                override fun onNothingSelected(parent: AdapterView<*>) {}
            }
    }

    private fun addField(hint: String) {
        val et = EditText(this)
        et.hint = hint
        et.setPadding(20, 20, 20, 20)

        et.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            setMargins(0, 12, 0, 0)
        }

        layoutDynamic.addView(et)
    }

    private fun showToast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}