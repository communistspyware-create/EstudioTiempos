package com.example.estudiotiempos

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.navigation.fragment.findNavController
import com.example.estudiotiempos.databinding.FragmentFirstBinding
import com.google.android.material.button.MaterialButton
import java.util.Locale
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.appcompat.app.AlertDialog
import androidx.activity.OnBackPressedCallback
import androidx.core.content.FileProvider
import android.content.Intent
import org.w3c.dom.Element
import android.os.Handler
import android.os.Looper
import android.widget.Filter
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.CheckBox
import android.widget.Toast
import com.google.android.material.textfield.TextInputEditText
import java.io.File
import java.io.FileInputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import jcifs.context.BaseContext
import jcifs.config.PropertyConfiguration
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbFile
import java.util.Properties

/**
 * A simple [Fragment] subclass as the default destination in the navigation.
 */
class FirstFragment : Fragment() {

    private var _binding: FragmentFirstBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentFirstBinding.inflate(inflater, container, false)
        return binding.root

    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.buttonNuevoEstudio.setOnClickListener {
            findNavController().navigate(R.id.action_FirstFragment_to_SecondFragment)
        }

        binding.buttonImportarEstudio.setOnClickListener {
            showCredentialsDialog { user, pass ->
                listarArchivosSMB(user, pass)
            }
        }

        cargarRelevamientos()

        val mostrarMensaje = arguments?.getBoolean("mostrarGuardando", false) ?: false
        if (mostrarMensaje) {
            mostrarMensajeGuardando()
        }

        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                requireActivity().finish()
            }
        })
    }

    private fun mostrarMensajeGuardando() {
        lifecycleScope.launch {
            binding.textViewGuardandoMain.visibility = View.VISIBLE
            binding.textViewGuardandoMain.animate().alpha(1f).setDuration(500).start()
            delay(2000)
            binding.textViewGuardandoMain.animate().alpha(0f).setDuration(500).withEndAction {
                binding.textViewGuardandoMain.visibility = View.GONE
            }.start()
        }
    }

    private fun showCredentialsDialog(onSuccess: (String, String) -> Unit) {
        val prefs = requireContext().getSharedPreferences("smb_prefs", android.content.Context.MODE_PRIVATE)
        val savedUser = prefs.getString("smb_user", "")
        val savedPass = prefs.getString("smb_pass", "")

        val dialogView = layoutInflater.inflate(R.layout.dialog_smb_credentials, null)
        val etUser = dialogView.findViewById<TextInputEditText>(R.id.edit_smb_user)
        val etPass = dialogView.findViewById<TextInputEditText>(R.id.edit_smb_password)
        val cbRemember = dialogView.findViewById<CheckBox>(R.id.checkbox_remember_credentials)

        etUser.setText(savedUser)
        etPass.setText(savedPass)

        AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .setPositiveButton("Enviar") { _, _ ->
                val user = etUser.text.toString()
                val pass = etPass.text.toString()

                if (cbRemember.isChecked) {
                    prefs.edit().putString("smb_user", user).putString("smb_pass", pass).apply()
                } else {
                    prefs.edit().remove("smb_user").remove("smb_pass").apply()
                }

                onSuccess(user, pass)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun enviarAServidorSMB(file: File, user: String, pass: String, forceOverwrite: Boolean = false) {
        val folderUrl = "smb://192.168.100.102/ArchivoProcesos/Data_App_tomaTiempos_v1/Receptor_estudios_xml/"
        
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val props = Properties()
                props.setProperty("jcifs.smb.client.minVersion", "SMB202")
                props.setProperty("jcifs.smb.client.maxVersion", "SMB311")
                props.setProperty("jcifs.resolveOrder", "DNS,BCAST")
                
                val config = PropertyConfiguration(props)
                val baseContext = BaseContext(config)
                val auth = NtlmPasswordAuthenticator(null, user, pass)
                val context = baseContext.withCredentials(auth)

                val parentFolder = SmbFile(folderUrl, context)
                var finalFileName = file.name
                
                if (!forceOverwrite) {
                    var count = 1
                    val baseName = if (finalFileName.contains(".")) finalFileName.substringBeforeLast(".") else finalFileName
                    val extension = if (finalFileName.contains(".")) "." + finalFileName.substringAfterLast(".") else ""

                    while (SmbFile(parentFolder, finalFileName).exists()) {
                        finalFileName = "$baseName($count)$extension"
                        count++
                    }
                }

                SmbFile(parentFolder, finalFileName).use { smbFile ->
                    smbFile.outputStream.use { output ->
                        file.inputStream().use { input ->
                            input.copyTo(output)
                        }
                    }
                }
                
                val sentPrefs = requireContext().getSharedPreferences("sent_studies_prefs", android.content.Context.MODE_PRIVATE)
                sentPrefs.edit().putBoolean(file.name, true).apply()
                
                withContext(Dispatchers.Main) {
                    val msg = if (forceOverwrite) "Archivo sobreescrito con éxito en la red" 
                             else "Archivo enviado con éxito a la red como: $finalFileName"
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    AlertDialog.Builder(requireContext())
                        .setTitle("Error de Red")
                        .setMessage("No se pudo enviar el archivo a: \\\\192.168.100.102\\ArchivoProcesos\\Data_App_tomaTiempos_v1\\Receptor_estudios_xml\n\nError: ${e.localizedMessage}\n\nAsegúrese de estar conectado a la red local y que las credenciales sean correctas.")
                        .setPositiveButton("Aceptar", null)
                        .show()
                }
            }
        }
    }

    private fun compartirArchivo(file: File) {
        val uri = FileProvider.getUriForFile(
            requireContext(),
            "${requireContext().packageName}.fileprovider",
            file
        )

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/xml"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            setPackage("com.whatsapp")
        }

        try {
            startActivity(intent)
        } catch (e: Exception) {
            // Si WhatsApp no está instalado, usar el selector genérico
            val shareIntent = Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/xml"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, "Compartir estudio")
            startActivity(shareIntent)
        }
    }

    private fun cargarRelevamientos() {
        binding.containerRelevamientos.removeAllViews()

        val files = requireContext().filesDir.listFiles { _, name -> 
            name.endsWith(".xml") 
        } ?: return

        for (file in files) {
            try {
                val dbFactory = DocumentBuilderFactory.newInstance()
                val dBuilder = dbFactory.newDocumentBuilder()
                val doc = dBuilder.parse(file)
                doc.documentElement.normalize()

                val cabecera = doc.getElementsByTagName("cabecera").item(0) as Element
                val codigo = cabecera.getElementsByTagName("codigo").item(0).textContent
                val pieza = cabecera.getElementsByTagName("pieza").item(0).textContent
                val fecha = cabecera.getElementsByTagName("fecha").item(0).textContent
                val sector = cabecera.getElementsByTagName("sector").item(0).textContent
                val operacion = cabecera.getElementsByTagName("operacion").item(0).textContent
                val puesto = cabecera.getElementsByTagName("puesto").item(0).textContent
                val operario = cabecera.getElementsByTagName("operario").item(0).textContent
                val cantidadOperarios = if (cabecera.getElementsByTagName("cantidad_operarios").length > 0)
                    cabecera.getElementsByTagName("cantidad_operarios").item(0).textContent else "1"
                val experiencia = cabecera.getElementsByTagName("experiencia").item(0).textContent
                val analista = if (cabecera.getElementsByTagName("analista").length > 0) 
                    cabecera.getElementsByTagName("analista").item(0).textContent else ""

                val buttonText = "$sector//$operacion//$codigo".uppercase(Locale.getDefault())

                val itemLayout = layoutInflater.inflate(R.layout.item_relevamiento_button, binding.containerRelevamientos, false)
                val btnItem = itemLayout.findViewById<MaterialButton>(R.id.button_relevamiento_item)
                val btnCompartir = itemLayout.findViewById<MaterialButton>(R.id.button_compartir_item)
                val btnEliminar = itemLayout.findViewById<MaterialButton>(R.id.button_eliminar_relevamiento)

                btnItem.text = buttonText
                btnItem.setOnClickListener {
                    val bundle = Bundle().apply {
                        putString("codigo", codigo)
                        putString("pieza", pieza)
                        putString("fecha", fecha)
                        putString("puesto", puesto)
                        putString("sector", sector)
                        putString("operacion", operacion)
                        putString("operario", operario)
                        putString("cantidadOperarios", cantidadOperarios)
                        putString("experiencia", experiencia)
                        putString("analista", analista)
                    }
                    findNavController().navigate(R.id.action_FirstFragment_to_ThirdFragment, bundle)
                }

                btnCompartir.setOnClickListener {
                    val sentPrefs = requireContext().getSharedPreferences("sent_studies_prefs", android.content.Context.MODE_PRIVATE)
                    val alreadySent = sentPrefs.getBoolean(file.name, false)

                    if (alreadySent) {
                        AlertDialog.Builder(requireContext())
                            .setTitle("Aviso de Reenvío")
                            .setMessage("ATENCION: está a punto de sobreescribir el estudio en la base de datos, ¿está seguro que desea hacerlo?")
                            .setPositiveButton("Sí, sobreescribir") { _, _ ->
                                showCredentialsDialog { user, pass ->
                                    enviarAServidorSMB(file, user, pass, true)
                                }
                            }
                            .setNegativeButton("No", null)
                            .show()
                    } else {
                        showCredentialsDialog { user, pass ->
                            enviarAServidorSMB(file, user, pass, false)
                        }
                    }
                }

                var clicks = 0
                var lastClickTime = 0L
                val clickHandler = Handler(Looper.getMainLooper())
                var runnable: Runnable? = null

                btnEliminar.setOnClickListener {
                    val now = System.currentTimeMillis()
                    if (now - lastClickTime > 1000) {
                        clicks = 0
                    }
                    clicks++
                    lastClickTime = now

                    runnable?.let { clickHandler.removeCallbacks(it) }

                    if (clicks >= 4) {
                        clicks = 0
                        showEditRelevamientoDialog(file, codigo, pieza, fecha, sector, operacion, puesto, operario, experiencia, analista, cantidadOperarios)
                    } else {
                        val currentRunnable = Runnable {
                            showEliminarRelevamientoDialog(file)
                            clicks = 0
                        }
                        runnable = currentRunnable
                        clickHandler.postDelayed(currentRunnable, 500)
                    }
                }

                binding.containerRelevamientos.addView(itemLayout)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun showEditRelevamientoDialog(
        file: File,
        codigo: String,
        pieza: String,
        fecha: String,
        sector: String,
        operacion: String,
        puesto: String,
        operario: String,
        experiencia: String,
        analista: String,
        cantidadOperarios: String
    ) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_edit_relevamiento, null)
        val etCodigo = dialogView.findViewById<TextInputEditText>(R.id.edit_codigo)
        val etPieza = dialogView.findViewById<TextInputEditText>(R.id.edit_pieza)
        val etFecha = dialogView.findViewById<TextInputEditText>(R.id.edit_fecha)
        val acSector = dialogView.findViewById<AutoCompleteTextView>(R.id.edit_sector)
        val etOperacion = dialogView.findViewById<TextInputEditText>(R.id.edit_operacion)
        val etPuesto = dialogView.findViewById<TextInputEditText>(R.id.edit_puesto)
        val etOperario = dialogView.findViewById<TextInputEditText>(R.id.edit_operario)
        val etCantidadOperarios = dialogView.findViewById<TextInputEditText>(R.id.edit_cantidad_operarios)
        val etExperiencia = dialogView.findViewById<TextInputEditText>(R.id.edit_experiencia)
        val acAnalista = dialogView.findViewById<AutoCompleteTextView>(R.id.edit_analista)

        etCodigo.setText(codigo)
        etPieza.setText(pieza)
        etFecha.setText(fecha)
        etOperacion.setText(operacion)
        etPuesto.setText(puesto)
        etOperario.setText(operario)
        etCantidadOperarios.setText(cantidadOperarios)
        etExperiencia.setText(experiencia)

        val sectores = resources.getStringArray(R.array.sectores_array)
        acSector.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, sectores))
        acSector.setText(sector, false)

        val analistas = arrayOf("M. GUTIERREZ", "R. CARLINI", "R. OVIEDO", "V. SALIS", "L.CORONEL")
        acAnalista.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, analistas))
        acAnalista.setText(analista, false)

        AlertDialog.Builder(requireContext())
            .setTitle("Editar Relevamiento")
            .setView(dialogView)
            .setPositiveButton("Guardar") { _, _ ->
                actualizarArchivoRelevamiento(
                    file,
                    etCodigo.text.toString(),
                    etPieza.text.toString(),
                    etFecha.text.toString(),
                    acSector.text.toString(),
                    etOperacion.text.toString(),
                    etPuesto.text.toString(),
                    etOperario.text.toString(),
                    etExperiencia.text.toString(),
                    acAnalista.text.toString(),
                    etCantidadOperarios.text.toString()
                )
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun actualizarArchivoRelevamiento(
        oldFile: File,
        newCodigo: String,
        newPieza: String,
        newFecha: String,
        newSector: String,
        newOperacion: String,
        newPuesto: String,
        newOperario: String,
        newExperiencia: String,
        newAnalista: String,
        newCantidadOperarios: String
    ) {
        try {
            val trimCodigo = newCodigo.trim()
            val trimOperacion= newOperacion.trim()
            val trimFecha = newFecha.trim()
            val trimPieza= newPieza.trim()


            val dbFactory = DocumentBuilderFactory.newInstance()
            val dBuilder = dbFactory.newDocumentBuilder()
            
            val fis = FileInputStream(oldFile)
            val doc = dBuilder.parse(fis)
            fis.close()

            doc.documentElement.normalize()

            // Actualizar Cabecera
            val cabecera = doc.getElementsByTagName("cabecera").item(0) as Element
            cabecera.getElementsByTagName("codigo").item(0).textContent = trimCodigo
            cabecera.getElementsByTagName("pieza").item(0).textContent = trimPieza
            cabecera.getElementsByTagName("fecha").item(0).textContent = trimFecha
            cabecera.getElementsByTagName("sector").item(0).textContent = newSector.trim()
            cabecera.getElementsByTagName("operacion").item(0).textContent = newOperacion.trim()
            cabecera.getElementsByTagName("puesto").item(0).textContent = newPuesto.trim()
            cabecera.getElementsByTagName("operario").item(0).textContent = newOperario.trim()
            cabecera.getElementsByTagName("experiencia").item(0).textContent = newExperiencia.trim()
            
            val cantOperList = cabecera.getElementsByTagName("cantidad_operarios")
            if (cantOperList.length > 0) {
                cantOperList.item(0).textContent = newCantidadOperarios.trim()
            } else {
                val newElem = doc.createElement("cantidad_operarios")
                newElem.textContent = newCantidadOperarios.trim()
                cabecera.appendChild(newElem)
            }

            val analistaList = cabecera.getElementsByTagName("analista")
            if (analistaList.length > 0) {
                analistaList.item(0).textContent = newAnalista.trim()
            } else {
                val newAnalistaElem = doc.createElement("analista")
                newAnalistaElem.textContent = newAnalista.trim()
                cabecera.appendChild(newAnalistaElem)
            }

            // Guardar cambios en el archivo (posiblemente nuevo nombre)
            val newFileName = "${trimCodigo}_${trimOperacion}_${trimFecha.replace("/", "-")}.xml"
            val newFile = File(requireContext().filesDir, newFileName)

            val transformerFactory = TransformerFactory.newInstance()
            val transformer = transformerFactory.newTransformer()
            transformer.setOutputProperty(OutputKeys.INDENT, "yes")
            val source = DOMSource(doc)
            val result = StreamResult(newFile)
            transformer.transform(source, result)

            // Si el nombre cambió, eliminar el viejo para evitar duplicados
            if (oldFile.name != newFileName) {
                oldFile.delete()
            }

            cargarRelevamientos()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun showEliminarRelevamientoDialog(file: File) {
        AlertDialog.Builder(requireContext())
            .setMessage(R.string.msg_confirmar_borrado_relevamiento)
            .setPositiveButton(R.string.btn_aceptar) { _, _ ->
                if (file.delete()) {
                    cargarRelevamientos()
                }
            }
            .setNegativeButton(R.string.btn_cancelar, null)
            .show()
    }

    private fun listarArchivosSMB(user: String, pass: String) {
        val folderUrl = "smb://192.168.100.102/ArchivoProcesos/Data_App_tomaTiempos_v1/Receptor_estudios_xml/"
        
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val props = Properties()
                props.setProperty("jcifs.smb.client.minVersion", "SMB202")
                props.setProperty("jcifs.smb.client.maxVersion", "SMB311")
                props.setProperty("jcifs.resolveOrder", "DNS,BCAST")
                
                val config = PropertyConfiguration(props)
                val baseContext = BaseContext(config)
                val auth = NtlmPasswordAuthenticator(null, user, pass)
                val context = baseContext.withCredentials(auth)

                val folder = SmbFile(folderUrl, context)
                val xmlFiles = folder.listFiles { _, name -> name.lowercase().endsWith(".xml") }
                val fileNames = xmlFiles.map { it.name }

                withContext(Dispatchers.Main) {
                    if (fileNames.isEmpty()) {
                        Toast.makeText(requireContext(), "No se encontraron estudios en la red", Toast.LENGTH_SHORT).show()
                    } else {
                        showImportDialog(fileNames, user, pass)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(requireContext(), "Error al conectar con la red: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showImportDialog(fileNames: List<String>, user: String, pass: String) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_importar_estudio, null)
        val autoComplete = dialogView.findViewById<AutoCompleteTextView>(R.id.autoComplete_estudios_red)
        
        // Adaptador personalizado para buscar coincidencia en cualquier parte del nombre (contains)
        val adapter = object : ArrayAdapter<String>(requireContext(), android.R.layout.simple_dropdown_item_1line, fileNames.toMutableList()) {
            override fun getFilter(): Filter {
                return object : Filter() {
                    override fun performFiltering(constraint: CharSequence?): FilterResults {
                        val results = FilterResults()
                        val suggestions = if (constraint == null || constraint.isEmpty()) {
                            fileNames
                        } else {
                            val filterPattern = constraint.toString().lowercase().trim()
                            fileNames.filter { it.lowercase().contains(filterPattern) }
                        }
                        results.values = suggestions
                        results.count = suggestions.size
                        return results
                    }

                    @Suppress("UNCHECKED_CAST")
                    override fun publishResults(constraint: CharSequence?, results: FilterResults?) {
                        clear()
                        if (results != null && results.count > 0) {
                            addAll(results.values as List<String>)
                        }
                        notifyDataSetChanged()
                    }
                }
            }
        }
        
        autoComplete.setAdapter(adapter)
        autoComplete.threshold = 1

        AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .setPositiveButton("Importar") { _, _ ->
                val selectedFile = autoComplete.text.toString()
                if (selectedFile.isNotEmpty()) {
                    descargarArchivoSMB(selectedFile, user, pass)
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun descargarArchivoSMB(fileName: String, user: String, pass: String) {
        val folderUrl = "smb://192.168.100.102/ArchivoProcesos/Data_App_tomaTiempos_v1/Receptor_estudios_xml/"

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val props = Properties()
                props.setProperty("jcifs.smb.client.minVersion", "SMB202")
                props.setProperty("jcifs.smb.client.maxVersion", "SMB311")
                
                val config = PropertyConfiguration(props)
                val baseContext = BaseContext(config)
                val auth = NtlmPasswordAuthenticator(null, user, pass)
                val context = baseContext.withCredentials(auth)

                val parentFolder = SmbFile(folderUrl, context)
                val smbFile = SmbFile(parentFolder, fileName)
                val localFile = File(requireContext().filesDir, fileName)

                smbFile.inputStream.use { input ->
                    localFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }

                withContext(Dispatchers.Main) {
                    Toast.makeText(requireContext(), "Estudio importado con éxito", Toast.LENGTH_SHORT).show()
                    cargarRelevamientos()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(requireContext(), "Error al importar: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}