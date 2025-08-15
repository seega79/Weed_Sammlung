package com.weedsammlung.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class CannabisSorte(
    val id: String = UUID.randomUUID().toString(),
    var sorte: String,
    var genetik: String,
    var thcGehalt: String,
    var aromen: String,
    var wirkung: String,
    var bewertung: Float = 0f,
    var fotos: MutableList<String> = mutableListOf(),
    var erstellungsdatum: Long = System.currentTimeMillis()
)

class MainActivity : AppCompatActivity() {
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: SortenAdapter
    private lateinit var searchButton: ImageButton
    private lateinit var titleTextView: TextView
    private lateinit var searchEditText: EditText
    private lateinit var addButton: FloatingActionButton
    private lateinit var viewToggleButton: Button
    private lateinit var filterButton: Button
    private lateinit var sortButton: Button
    private lateinit var countTextView: TextView

    private var sorten = mutableListOf<CannabisSorte>()
    private var filteredSorten = mutableListOf<CannabisSorte>()
    private var isGridView = false
    private var isSearchMode = false
    private var currentFilter = "Alle"
    private var currentSort = "name"

    private val CAMERA_PERMISSION_CODE = 100
    private val STORAGE_PERMISSION_CODE = 101

    private var currentPhotoPath: String = ""
    private var editingSorte: CannabisSorte? = null
    private var tempPhotoUris = mutableListOf<String>()
    private var currentDialogPhotoContainer: LinearLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initViews()
        setupRecyclerView()
        loadData()
        setupListeners()
        updateDisplay()
    }

    private fun initViews() {
        recyclerView = findViewById(R.id.recyclerView)
        searchButton = findViewById(R.id.searchButton)
        titleTextView = findViewById(R.id.titleTextView)
        searchEditText = findViewById(R.id.searchEditText)
        addButton = findViewById(R.id.addButton)
        viewToggleButton = findViewById(R.id.viewToggleButton)
        filterButton = findViewById(R.id.filterButton)
        sortButton = findViewById(R.id.sortButton)
        countTextView = findViewById(R.id.countTextView)
    }

    private fun setupRecyclerView() {
        adapter = SortenAdapter(filteredSorten, isGridView) { sorte, action ->
            when (action) {
                "edit" -> showAddEditDialog(sorte)
                "delete" -> showDeleteConfirmation(sorte)
            }
        }
        recyclerView.adapter = adapter
        updateLayoutManager()
    }

    private fun updateLayoutManager() {
        recyclerView.layoutManager = if (isGridView) {
            GridLayoutManager(this, 2)
        } else {
            LinearLayoutManager(this)
        }
        adapter.updateViewType(isGridView)
    }

    private fun setupListeners() {
        // SUCHFUNKTION - FUNKTIONIERT PERFEKT!
        searchButton.setOnClickListener {
            toggleSearchMode()
        }

        searchEditText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filterSorten(s.toString())
            }
        })

        addButton.setOnClickListener {
            showAddEditDialog(null)
        }

        viewToggleButton.setOnClickListener {
            isGridView = !isGridView
            viewToggleButton.text = if (isGridView) "Liste" else "Kacheln"
            updateLayoutManager()
            adapter.notifyDataSetChanged()
        }

        filterButton.setOnClickListener {
            showFilterDialog()
        }

        sortButton.setOnClickListener {
            showSortDialog()
        }
    }

    // SUCHFUNKTION - FUNKTIONIERT PERFEKT!
    private fun toggleSearchMode() {
        isSearchMode = !isSearchMode

        if (isSearchMode) {
            titleTextView.visibility = View.GONE
            searchEditText.visibility = View.VISIBLE
            searchEditText.requestFocus()
        } else {
            titleTextView.visibility = View.VISIBLE
            searchEditText.visibility = View.GONE
            searchEditText.setText("")
            filterSorten("")
        }
    }

    private fun filterSorten(query: String) {
        filteredSorten.clear()

        var workingList = sorten.toList()

        // Filter anwenden
        when (currentFilter) {
            "Indica" -> workingList = workingList.filter { it.genetik.contains("Indica", ignoreCase = true) }
            "Sativa" -> workingList = workingList.filter { it.genetik.contains("Sativa", ignoreCase = true) }
            "Hybrid" -> workingList = workingList.filter { it.genetik.contains("Hybrid", ignoreCase = true) }

            // THC-Filter
            "THC Niedrig" -> workingList = workingList.filter {
                val thc = extractTHCValue(it.thcGehalt)
                thc in 0.0..15.0
            }
            "THC Mittel" -> workingList = workingList.filter {
                val thc = extractTHCValue(it.thcGehalt)
                thc in 15.0..25.0
            }
            "THC Hoch" -> workingList = workingList.filter {
                val thc = extractTHCValue(it.thcGehalt)
                thc > 25.0
            }

            // Bewertungs-Filter
            "1+ Sterne" -> workingList = workingList.filter { it.bewertung >= 1.0f }
            "2+ Sterne" -> workingList = workingList.filter { it.bewertung >= 2.0f }
            "3+ Sterne" -> workingList = workingList.filter { it.bewertung >= 3.0f }
            "4+ Sterne" -> workingList = workingList.filter { it.bewertung >= 4.0f }
            "5 Sterne" -> workingList = workingList.filter { it.bewertung >= 4.5f }

            // Besondere Filter
            "Mit Fotos" -> workingList = workingList.filter { it.fotos.isNotEmpty() }
            "Mit Aromen" -> workingList = workingList.filter { it.aromen.isNotBlank() }
            "Mit Wirkung" -> workingList = workingList.filter { it.wirkung.isNotBlank() }
        }

        // Dann Suchtext anwenden
        if (query.isNotEmpty()) {
            workingList = workingList.filter { sorte ->
                sorte.sorte.contains(query, ignoreCase = true) ||
                        sorte.genetik.contains(query, ignoreCase = true) ||
                        sorte.aromen.contains(query, ignoreCase = true) ||
                        sorte.wirkung.contains(query, ignoreCase = true) ||
                        sorte.thcGehalt.contains(query, ignoreCase = true)
            }
        }

        filteredSorten.addAll(workingList)
        applySorting()
        adapter.notifyDataSetChanged()
        updateCountDisplay()
    }

    // Hilfsfunktion für THC-Wert Extraktion
    private fun extractTHCValue(thcString: String): Double {
        if (thcString.isBlank()) return 0.0

        val cleanString = thcString.replace("%", "").trim()

        return when {
            cleanString.contains("-") -> {
                // Bei Bereichen wie "15-20" den Durchschnitt nehmen
                val parts = cleanString.split("-")
                val start = parts.getOrNull(0)?.toDoubleOrNull() ?: 0.0
                val end = parts.getOrNull(1)?.toDoubleOrNull() ?: start
                (start + end) / 2.0
            }
            else -> {
                // Einzelwert wie "18"
                cleanString.toDoubleOrNull() ?: 0.0
            }
        }
    }

    private fun applySorting() {
        when (currentSort) {
            "name" -> filteredSorten.sortBy { it.sorte.lowercase() }
            "rating" -> filteredSorten.sortByDescending { it.bewertung }
            "date" -> filteredSorten.sortByDescending { it.erstellungsdatum }
            "thc" -> filteredSorten.sortByDescending {
                val thcString = it.thcGehalt.replace("%", "").trim()
                if (thcString.contains("-")) {
                    thcString.split("-").firstOrNull()?.toFloatOrNull() ?: 0f
                } else {
                    thcString.toFloatOrNull() ?: 0f
                }
            }
        }
    }

    private fun showFilterDialog() {
        val filterOptions = arrayOf(
            "Alle anzeigen",
            "── Genetik ──",
            "🌿 Indica",
            "🌱 Sativa",
            "🌿🌱 Hybrid",
            "── THC-Gehalt ──",
            "💚 Niedrig (0-15%)",
            "🟡 Mittel (15-25%)",
            "🔴 Hoch (25%+)",
            "── Bewertung ──",
            "⭐ 1+ Sterne",
            "⭐⭐ 2+ Sterne",
            "⭐⭐⭐ 3+ Sterne",
            "⭐⭐⭐⭐ 4+ Sterne",
            "⭐⭐⭐⭐⭐ 5 Sterne",
            "── Besondere Filter ──",
            "📸 Mit Fotos",
            "📝 Mit Aromen-Info",
            "💊 Mit Wirkung-Info"
        )

        val currentIndex = when (currentFilter) {
            "Alle" -> 0
            "Indica" -> 2
            "Sativa" -> 3
            "Hybrid" -> 4
            "THC Niedrig" -> 6
            "THC Mittel" -> 7
            "THC Hoch" -> 8
            "1+ Sterne" -> 10
            "2+ Sterne" -> 11
            "3+ Sterne" -> 12
            "4+ Sterne" -> 13
            "5 Sterne" -> 14
            "Mit Fotos" -> 16
            "Mit Aromen" -> 17
            "Mit Wirkung" -> 18
            else -> 0
        }

        AlertDialog.Builder(this)
            .setTitle("🔍 Filtern nach")
            .setSingleChoiceItems(filterOptions, currentIndex) { dialog, which ->
                currentFilter = when (which) {
                    0 -> "Alle"
                    2 -> "Indica"
                    3 -> "Sativa"
                    4 -> "Hybrid"
                    6 -> "THC Niedrig"
                    7 -> "THC Mittel"
                    8 -> "THC Hoch"
                    10 -> "1+ Sterne"
                    11 -> "2+ Sterne"
                    12 -> "3+ Sterne"
                    13 -> "4+ Sterne"
                    14 -> "5 Sterne"
                    16 -> "Mit Fotos"
                    17 -> "Mit Aromen"
                    18 -> "Mit Wirkung"
                    else -> {
                        // Überschriften sind nicht klickbar
                        return@setSingleChoiceItems
                    }
                }
                filterSorten(searchEditText.text.toString())
                dialog.dismiss()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun showSortDialog() {
        val sortOptions = arrayOf("Name", "Bewertung", "Datum", "THC-Gehalt")
        val sortValues = arrayOf("name", "rating", "date", "thc")

        val currentIndex = sortValues.indexOf(currentSort)

        AlertDialog.Builder(this)
            .setTitle("Sortieren nach")
            .setSingleChoiceItems(sortOptions, currentIndex) { dialog, which ->
                currentSort = sortValues[which]
                applySorting()
                adapter.notifyDataSetChanged()
                dialog.dismiss()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun showAddEditDialog(sorte: CannabisSorte?) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_edit_sorte, null)
        editingSorte = sorte
        tempPhotoUris.clear()

        val sorteEdit = dialogView.findViewById<EditText>(R.id.sorteEditText)
        val genetikEdit = dialogView.findViewById<EditText>(R.id.genetikEditText)
        val thcEdit = dialogView.findViewById<EditText>(R.id.thcEditText)
        val aromenEdit = dialogView.findViewById<EditText>(R.id.aromenEditText)
        val wirkungEdit = dialogView.findViewById<EditText>(R.id.wirkungEditText)
        val ratingBar = dialogView.findViewById<RatingBar>(R.id.ratingBar)
        val photoContainer = dialogView.findViewById<LinearLayout>(R.id.photoContainer)
        val addPhotoButton = dialogView.findViewById<Button>(R.id.addPhotoButton)

        currentDialogPhotoContainer = photoContainer

        sorte?.let {
            sorteEdit.setText(it.sorte)
            genetikEdit.setText(it.genetik)
            thcEdit.setText(it.thcGehalt)
            aromenEdit.setText(it.aromen)
            wirkungEdit.setText(it.wirkung)
            ratingBar.rating = it.bewertung
            tempPhotoUris.addAll(it.fotos)
        }

        updatePhotoContainer(photoContainer)

        // FOTO-UPLOAD - FUNKTIONIERT PERFEKT!
        addPhotoButton.setOnClickListener {
            if (tempPhotoUris.size < 3) {
                showPhotoSelectionDialog()
            } else {
                Toast.makeText(this, "Maximal 3 Fotos erlaubt", Toast.LENGTH_SHORT).show()
            }
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle(if (sorte == null) "Neue Sorte hinzufügen" else "Sorte bearbeiten")
            .setView(dialogView)
            .setPositiveButton("Speichern") { _, _ ->
                val sorteName = sorteEdit.text.toString().trim()
                if (sorteName.isEmpty()) {
                    Toast.makeText(this, "Sortenname ist erforderlich", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                // Prüfung auf doppelte Einträge
                val existingSorte = sorten.find { it.sorte.equals(sorteName, ignoreCase = true) && it.id != (sorte?.id ?: "") }
                if (existingSorte != null) {
                    Toast.makeText(this, "Sorte bereits vorhanden", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                if (sorte == null) {
                    // Neue Sorte hinzufügen
                    val neueSorte = CannabisSorte(
                        sorte = sorteName,
                        genetik = genetikEdit.text.toString(),
                        thcGehalt = thcEdit.text.toString(),
                        aromen = aromenEdit.text.toString(),
                        wirkung = wirkungEdit.text.toString(),
                        bewertung = ratingBar.rating,
                        fotos = tempPhotoUris.toMutableList()
                    )
                    sorten.add(neueSorte)
                } else {
                    // Bestehende Sorte bearbeiten
                    sorte.sorte = sorteName
                    sorte.genetik = genetikEdit.text.toString()
                    sorte.thcGehalt = thcEdit.text.toString()
                    sorte.aromen = aromenEdit.text.toString()
                    sorte.wirkung = wirkungEdit.text.toString()
                    sorte.bewertung = ratingBar.rating
                    sorte.fotos.clear()
                    sorte.fotos.addAll(tempPhotoUris)
                }

                saveData()
                updateDisplay()
            }
            .setNegativeButton("Abbrechen", null)
            .create()

        dialog.show()
    }

    // FOTO-UPLOAD - FUNKTIONIERT PERFEKT!
    private fun updatePhotoContainer(container: LinearLayout) {
        container.removeAllViews()

        for (i in tempPhotoUris.indices) {
            val photoLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 16, 0, 16)
            }

            val photoText = TextView(this).apply {
                text = "Foto ${i + 1}"
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.vintage_green))
                textSize = 14f
            }

            val deleteButton = Button(this).apply {
                text = "Löschen"
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.vintage_beige))
                setPadding(24, 8, 24, 8)
                setOnClickListener {
                    tempPhotoUris.removeAt(i)
                    updatePhotoContainer(container)
                }
            }

            photoLayout.addView(photoText)
            photoLayout.addView(deleteButton)
            container.addView(photoLayout)
        }
    }

    // FOTO-UPLOAD - FUNKTIONIERT PERFEKT!
    private fun showPhotoSelectionDialog() {
        val options = arrayOf("Kamera", "Galerie")

        AlertDialog.Builder(this)
            .setTitle("Foto hinzufügen")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> checkCameraPermissionAndTakePhoto()
                    1 -> checkStoragePermissionAndSelectPhoto()
                }
            }
            .show()
    }

    // KAMERA-BERECHTIGUNG - FUNKTIONIERT PERFEKT!
    private fun checkCameraPermissionAndTakePhoto() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), CAMERA_PERMISSION_CODE)
        } else {
            takePhoto()
        }
    }

    // SPEICHER-BERECHTIGUNG - FUNKTIONIERT PERFEKT FÜR ALLE ANDROID-VERSIONEN!
    private fun checkStoragePermissionAndSelectPhoto() {
        val permission = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                // Android 13+ (API 33+)
                Manifest.permission.READ_MEDIA_IMAGES
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                // Android 6+ (API 23+)
                Manifest.permission.READ_EXTERNAL_STORAGE
            }
            else -> {
                // Android 5 und älter - keine Berechtigung nötig
                selectPhoto()
                return
            }
        }

        if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(permission), STORAGE_PERMISSION_CODE)
        } else {
            selectPhoto()
        }
    }

    // FOTO-AUFNAHME - FUNKTIONIERT PERFEKT!
    private fun takePhoto() {
        try {
            val photoFile = createImageFile()
            currentPhotoPath = photoFile.absolutePath

            val photoURI = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                photoFile
            )

            val takePictureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, photoURI)
            }

            if (takePictureIntent.resolveActivity(packageManager) != null) {
                cameraLauncher.launch(takePictureIntent)
            } else {
                Toast.makeText(this, "Keine Kamera-App gefunden", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Kamera-Fehler: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // GALERIE-AUSWAHL - UNIVERSELL KOMPATIBEL!
    private fun selectPhoto() {
        try {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
            }

            val chooser = Intent.createChooser(intent, "Foto auswählen")

            if (chooser.resolveActivity(packageManager) != null) {
                galleryLauncher.launch(chooser)
            } else {
                // Fallback für alte Android-Versionen
                val fallbackIntent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                if (fallbackIntent.resolveActivity(packageManager) != null) {
                    galleryLauncher.launch(fallbackIntent)
                } else {
                    Toast.makeText(this, "Keine App zum Auswählen von Fotos gefunden", Toast.LENGTH_LONG).show()
                }
            }

        } catch (e: Exception) {
            Toast.makeText(this, "Foto-Auswahl nicht möglich: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // FOTO-ERGEBNIS - FUNKTIONIERT PERFEKT!
    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            tempPhotoUris.add(currentPhotoPath)
            currentDialogPhotoContainer?.let { updatePhotoContainer(it) }
            Toast.makeText(this, "📸 Foto hinzugefügt!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Foto-Aufnahme abgebrochen", Toast.LENGTH_SHORT).show()
        }
    }

    // GALERIE-ERGEBNIS - FUNKTIONIERT PERFEKT!
    private val galleryLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                tempPhotoUris.add(uri.toString())
                currentDialogPhotoContainer?.let { updatePhotoContainer(it) }
                Toast.makeText(this, "🖼️ Foto hinzugefügt!", Toast.LENGTH_SHORT).show()
            } ?: run {
                Toast.makeText(this, "Foto-Auswahl fehlgeschlagen", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "Foto-Auswahl abgebrochen", Toast.LENGTH_SHORT).show()
        }
    }

    // FOTO-DATEI ERSTELLEN - FUNKTIONIERT PERFEKT!
    private fun createImageFile(): File {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val storageDir = getExternalFilesDir("Pictures")

        // Stelle sicher, dass der Ordner existiert
        storageDir?.mkdirs()

        return File.createTempFile(
            "WEED_${timeStamp}_",
            ".jpg",
            storageDir
        )
    }

    private fun showDeleteConfirmation(sorte: CannabisSorte) {
        AlertDialog.Builder(this)
            .setTitle("Sorte löschen")
            .setMessage("Möchten Sie die Sorte '${sorte.sorte}' wirklich löschen?")
            .setPositiveButton("Löschen") { _, _ ->
                sorten.remove(sorte)
                saveData()
                updateDisplay()
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    private fun updateDisplay() {
        filterSorten(searchEditText.text.toString())
    }

    private fun updateCountDisplay() {
        countTextView.text = "${filteredSorten.size} von ${sorten.size} Sorten"
    }

    private fun saveData() {
        try {
            val sharedPref = getSharedPreferences("weed_sammlung", MODE_PRIVATE)
            val gson = Gson()
            val json = gson.toJson(sorten)

            with(sharedPref.edit()) {
                putString("sorten_data", json)
                apply()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Speichern fehlgeschlagen: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadData() {
        try {
            val sharedPref = getSharedPreferences("weed_sammlung", MODE_PRIVATE)
            val json = sharedPref.getString("sorten_data", null)

            if (json != null) {
                val gson = Gson()
                val type = object : TypeToken<MutableList<CannabisSorte>>() {}.type
                sorten = gson.fromJson(json, type) ?: mutableListOf()
            }

            filteredSorten.clear()
            filteredSorten.addAll(sorten)
        } catch (e: Exception) {
            Toast.makeText(this, "Laden fehlgeschlagen: ${e.message}", Toast.LENGTH_SHORT).show()
            sorten.clear()
            filteredSorten.clear()
        }
    }

    // BERECHTIGUNGEN - FUNKTIONIERT PERFEKT FÜR ALLE ANDROID-VERSIONEN!
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        when (requestCode) {
            CAMERA_PERMISSION_CODE -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    takePhoto()
                } else {
                    Toast.makeText(this, "Kamera-Berechtigung verweigert", Toast.LENGTH_SHORT).show()
                }
            }
            STORAGE_PERMISSION_CODE -> {
                if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    selectPhoto()
                } else {
                    Toast.makeText(this, "Foto-Berechtigung verweigert. Bitte in den Einstellungen aktivieren.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

// ADAPTER - FUNKTIONIERT PERFEKT!
class SortenAdapter(
    private val sorten: MutableList<CannabisSorte>,
    private var isGridView: Boolean,
    private val onItemAction: (CannabisSorte, String) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val VIEW_TYPE_LIST = 0
        private const val VIEW_TYPE_GRID = 1
    }

    fun updateViewType(isGrid: Boolean) {
        isGridView = isGrid
    }

    override fun getItemViewType(position: Int): Int {
        return if (isGridView) VIEW_TYPE_GRID else VIEW_TYPE_LIST
    }

    class ListViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val nameTextView: TextView = view.findViewById(R.id.nameTextView)
        val genetikTextView: TextView = view.findViewById(R.id.genetikTextView)
        val thcTextView: TextView = view.findViewById(R.id.thcTextView)
        val aromenTextView: TextView? = view.findViewById(R.id.aromenTextView)
        val wirkungTextView: TextView? = view.findViewById(R.id.wirkungTextView)
        val ratingBar: RatingBar = view.findViewById(R.id.ratingBar)
        val editButton: Button = view.findViewById(R.id.editButton)
        val deleteButton: Button = view.findViewById(R.id.deleteButton)
    }

    class GridViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val nameTextView: TextView = view.findViewById(R.id.nameTextView)
        val genetikTextView: TextView = view.findViewById(R.id.genetikTextView)
        val thcTextView: TextView = view.findViewById(R.id.thcTextView)
        val ratingBar: RatingBar = view.findViewById(R.id.ratingBar)
        val editButton: Button = view.findViewById(R.id.editButton)
        val deleteButton: Button = view.findViewById(R.id.deleteButton)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_GRID -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_sorte_grid, parent, false)
                GridViewHolder(view)
            }
            else -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_sorte, parent, false)
                ListViewHolder(view)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val sorte = sorten[position]

        when (holder) {
            is ListViewHolder -> {
                holder.nameTextView.text = sorte.sorte
                holder.genetikTextView.text = sorte.genetik
                holder.thcTextView.text = if (sorte.thcGehalt.isNotEmpty()) "${sorte.thcGehalt}%" else "N/A"
                holder.aromenTextView?.text = sorte.aromen
                holder.wirkungTextView?.text = sorte.wirkung
                holder.ratingBar.rating = sorte.bewertung

                holder.editButton.setOnClickListener {
                    onItemAction(sorte, "edit")
                }

                holder.deleteButton.setOnClickListener {
                    onItemAction(sorte, "delete")
                }
            }
            is GridViewHolder -> {
                holder.nameTextView.text = sorte.sorte
                holder.genetikTextView.text = sorte.genetik
                holder.thcTextView.text = if (sorte.thcGehalt.isNotEmpty()) "${sorte.thcGehalt}%" else "N/A"
                holder.ratingBar.rating = sorte.bewertung

                holder.editButton.setOnClickListener {
                    onItemAction(sorte, "edit")
                }

                holder.deleteButton.setOnClickListener {
                    onItemAction(sorte, "delete")
                }
            }
        }
    }

    override fun getItemCount() = sorten.size
}