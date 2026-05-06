package com.example.estudiotiempos

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.view.*
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.MenuHost
import androidx.core.view.MenuProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.estudiotiempos.databinding.FragmentThirdBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.util.Xml
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

class ThirdFragment : Fragment() {

    private var _binding: FragmentThirdBinding? = null
    private val binding get() = _binding!!
    private var elementoCount = 0
    private var currentVideoIndicator: ImageView? = null

    private val videoLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            currentVideoIndicator?.visibility = View.VISIBLE
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentThirdBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val codigo = arguments?.getString("codigo") ?: ""
        val pieza = arguments?.getString("pieza") ?: ""
        val fecha = arguments?.getString("fecha") ?: ""
        val puesto = arguments?.getString("puesto") ?: ""
        
        val title = "$codigo // $pieza"
        (activity as? AppCompatActivity)?.supportActionBar?.title = title.uppercase(Locale.getDefault())

        binding.textViewFecha.text = getString(R.string.display_fecha, fecha.uppercase(Locale.getDefault()))
        binding.textViewPuesto.text = getString(R.string.display_puesto, puesto.uppercase(Locale.getDefault()))

        cargarDetallesRelevamiento()

        binding.buttonAddElemento.setOnClickListener {
            addNewElemento()
        }

        // Manejar el retroceso
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                retrocederConGuardado()
            }
        })

        val menuHost: MenuHost = requireActivity()
        menuHost.addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {}
            override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                if (menuItem.itemId == android.R.id.home) {
                    retrocederConGuardado()
                    return true
                }
                return false
            }
        }, viewLifecycleOwner)
    }

    private fun retrocederConGuardado() {
        lifecycleScope.launch {
            guardarRelevamiento()
            val bundle = Bundle().apply {
                putBoolean("mostrarGuardando", true)
            }
            findNavController().navigate(R.id.action_ThirdFragment_to_FirstFragment, bundle)
        }
    }

    private fun addNewElemento(descripcion: String = "", ciclos: List<String> = emptyList(), rtm: String = "1", rep: String = "1/1") {
        elementoCount++
        val elementoView = layoutInflater.inflate(R.layout.item_elemento, binding.containerElementos, false)
        
        val tvNumero = elementoView.findViewById<TextView>(R.id.textView_numero)
        tvNumero.text = getString(R.string.formato_numero_elemento, elementoCount)
        
        val btnNuevoCiclo = elementoView.findViewById<MaterialButton>(R.id.button_nuevo_ciclo)
        val containerCiclos = elementoView.findViewById<LinearLayout>(R.id.container_ciclos)
        val etDescripcion = elementoView.findViewById<TextInputEditText>(R.id.editText_descripcion)
        val btnEliminar = elementoView.findViewById<MaterialButton>(R.id.button_eliminar_elemento)
        val acRtm = elementoView.findViewById<AutoCompleteTextView>(R.id.autoComplete_rtm)
        val etRep = elementoView.findViewById<TextInputEditText>(R.id.editText_rep)
        
        etDescripcion.filters = arrayOf(android.text.InputFilter.AllCaps())
        etDescripcion.setText(descripcion)

        val rtmOptions = arrayOf("0,5", "0,75", "1", "1,25")
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, rtmOptions)
        acRtm.setAdapter(adapter)
        acRtm.setText(rtm, false)

        etRep.setText(rep)

        btnEliminar.setOnClickListener {
            showEliminarElementoDialog(elementoView)
        }

        for (time in ciclos) {
            addCicloButton(containerCiclos, btnNuevoCiclo, time)
        }

        btnNuevoCiclo.setOnClickListener {
            showCronometroDialog(elementoView, true)
        }
        
        binding.containerElementos.addView(elementoView)
        
        binding.scrollViewElementos.post {
            binding.scrollViewElementos.fullScroll(View.FOCUS_DOWN)
        }
    }

    private fun showEliminarElementoDialog(elementoView: View) {
        AlertDialog.Builder(requireContext())
            .setMessage(R.string.msg_confirmar_borrado)
            .setPositiveButton(R.string.btn_aceptar) { _, _ ->
                binding.containerElementos.removeView(elementoView)
                reordenarNumeracionElementos()
            }
            .setNegativeButton(R.string.btn_cancelar, null)
            .show()
    }

    private fun reordenarNumeracionElementos() {
        elementoCount = 0
        for (i in 0 until binding.containerElementos.childCount) {
            elementoCount++
            val child = binding.containerElementos.getChildAt(i)
            val tvNumero = child.findViewById<TextView>(R.id.textView_numero)
            tvNumero.text = getString(R.string.formato_numero_elemento, elementoCount)
        }
    }

    private fun guardarRelevamiento() {
        val codigo = arguments?.getString("codigo") ?: ""
        val pieza = arguments?.getString("pieza") ?: ""
        val fecha = arguments?.getString("fecha") ?: ""
        val sector = arguments?.getString("sector") ?: ""
        val operacion = arguments?.getString("operacion") ?: ""
        val puesto = arguments?.getString("puesto") ?: ""
        val operario = arguments?.getString("operario") ?: ""
        val cantidadOperarios = arguments?.getString("cantidadOperarios") ?: ""
        val experiencia = arguments?.getString("experiencia") ?: ""
        val analista = arguments?.getString("analista") ?: ""

        val fileName = "${codigo}_${operacion}_${fecha.replace("/", "-")}.xml"
        val file = File(requireContext().filesDir, fileName)

        val xmlContent = StringBuilder()
        xmlContent.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        xmlContent.append("<relevamiento>\n")
        xmlContent.append("    <cabecera>\n")
        xmlContent.append("        <codigo>${escapeXml(codigo)}</codigo>\n")
        xmlContent.append("        <pieza>${escapeXml(pieza)}</pieza>\n")
        xmlContent.append("        <fecha>${escapeXml(fecha)}</fecha>\n")
        xmlContent.append("        <sector>${escapeXml(sector)}</sector>\n")
        xmlContent.append("        <operacion>${escapeXml(operacion)}</operacion>\n")
        xmlContent.append("        <puesto>${escapeXml(puesto)}</puesto>\n")
        xmlContent.append("        <operario>${escapeXml(operario)}</operario>\n")
        xmlContent.append("        <cantidad_operarios>${escapeXml(cantidadOperarios)}</cantidad_operarios>\n")
        xmlContent.append("        <experiencia>${escapeXml(experiencia)}</experiencia>\n")
        xmlContent.append("        <analista>${escapeXml(analista)}</analista>\n")
        xmlContent.append("    </cabecera>\n")
        xmlContent.append("    <elementos>\n")

        for (i in 0 until binding.containerElementos.childCount) {
            val elementoView = binding.containerElementos.getChildAt(i)
            val etDescripcion = elementoView.findViewById<TextInputEditText>(R.id.editText_descripcion)
            val acRtm = elementoView.findViewById<AutoCompleteTextView>(R.id.autoComplete_rtm)
            val etRep = elementoView.findViewById<TextInputEditText>(R.id.editText_rep)
            val containerCiclos = elementoView.findViewById<LinearLayout>(R.id.container_ciclos)
            
            val desc = etDescripcion.text.toString()
            val rtmValue = acRtm.text.toString()
            val repValue = etRep.text.toString()
            xmlContent.append("        <elemento>\n")
            xmlContent.append("            <descripcion>${escapeXml(desc)}</descripcion>\n")
            xmlContent.append("            <rtm>${escapeXml(rtmValue)}</rtm>\n")
            xmlContent.append("            <rep>${escapeXml(repValue)}</rep>\n")
            xmlContent.append("            <ciclos>\n")
            
            for (j in 0 until containerCiclos.childCount) {
                val child = containerCiclos.getChildAt(j)
                if (child.id == R.id.layout_ciclo_root) {
                    val tvTime = child.findViewById<TextView>(R.id.textView_ciclo_time)
                    xmlContent.append("                <ciclo>${escapeXml(tvTime.text.toString())}</ciclo>\n")
                }
            }
            xmlContent.append("            </ciclos>\n")
            xmlContent.append("        </elemento>\n")
        }
        xmlContent.append("    </elementos>\n")
        xmlContent.append("</relevamiento>")

        try {
            FileOutputStream(file).use { it.write(xmlContent.toString().toByteArray()) }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun escapeXml(str: String): String {
        return str.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    private fun cargarDetallesRelevamiento() {
        val codigo = arguments?.getString("codigo") ?: ""
        val operacion = arguments?.getString("operacion") ?: ""
        val fecha = arguments?.getString("fecha") ?: ""
        
        val fileName = "${codigo}_${operacion}_${fecha.replace("/", "-")}.xml"
        val file = File(requireContext().filesDir, fileName)
        
        if (!file.exists()) return

        binding.containerElementos.removeAllViews()
        elementoCount = 0

        try {
            val dbFactory = DocumentBuilderFactory.newInstance()
            val dBuilder = dbFactory.newDocumentBuilder()
            val doc = dBuilder.parse(file)
            doc.documentElement.normalize()

            val nList = doc.getElementsByTagName("elemento")
            for (i in 0 until nList.length) {
                val nNode = nList.item(i)
                if (nNode.nodeType == Node.ELEMENT_NODE) {
                    val eElement = nNode as Element
                    val desc = eElement.getElementsByTagName("descripcion").item(0).textContent
                    val rtm = if (eElement.getElementsByTagName("rtm").length > 0)
                        eElement.getElementsByTagName("rtm").item(0).textContent else "1"
                    val rep = if (eElement.getElementsByTagName("rep").length > 0)
                        eElement.getElementsByTagName("rep").item(0).textContent else "1/1"
                    
                    val ciclosList = mutableListOf<String>()
                    val ciclosNodeList = eElement.getElementsByTagName("ciclo")
                    for (j in 0 until ciclosNodeList.length) {
                        ciclosList.add(ciclosNodeList.item(j).textContent)
                    }
                    addNewElemento(desc, ciclosList, rtm, rep)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onPause() {
        super.onPause()
        guardarRelevamiento()
    }

    private fun showCronometroDialog(elementoView: View, startAutomatically: Boolean = false) {
        val containerCiclos = elementoView.findViewById<LinearLayout>(R.id.container_ciclos)
        val btnNuevoCiclo = elementoView.findViewById<MaterialButton>(R.id.button_nuevo_ciclo)
        val etDescripcionOriginal = elementoView.findViewById<TextInputEditText>(R.id.editText_descripcion)
        val tvNumeroOriginal = elementoView.findViewById<TextView>(R.id.textView_numero)

        val dialogView = layoutInflater.inflate(R.layout.dialog_cronometro, null)
        val tvNumeroDialog = dialogView.findViewById<TextView>(R.id.textView_numero_dialog)
        val chronometer = dialogView.findViewById<Chronometer>(R.id.chronometer)
        
        tvNumeroDialog.text = tvNumeroOriginal.text

        val btnStartStop = dialogView.findViewById<MaterialButton>(R.id.button_start_stop)
        val btnDetenerFinal = dialogView.findViewById<MaterialButton>(R.id.button_detener_estudio)
        val etDescripcionDialog = dialogView.findViewById<TextInputEditText>(R.id.editText_descripcion_dialog)
        
        etDescripcionDialog.filters = arrayOf(android.text.InputFilter.AllCaps())
        etDescripcionDialog.setText(etDescripcionOriginal.text)
        
        val builder = AlertDialog.Builder(requireContext())
        builder.setView(dialogView)
        val dialog = builder.create()
        
        var isRunning = false

        fun iniciarCronometro() {
            etDescripcionOriginal.setText(etDescripcionDialog.text)
            chronometer.base = SystemClock.elapsedRealtime()
            chronometer.start()
            btnStartStop.text = getString(R.string.button_parcial)
            btnDetenerFinal.visibility = View.VISIBLE
            isRunning = true
        }
        
        btnStartStop.setOnClickListener {
            if (!isRunning) {
                iniciarCronometro()
            } else {
                chronometer.stop()
                etDescripcionOriginal.setText(etDescripcionDialog.text)
                val elapsedMillis = SystemClock.elapsedRealtime() - chronometer.base
                val seconds = (elapsedMillis / 1000) % 60
                val minutes = (elapsedMillis / (1000 * 60)) % 60
                val hours = (elapsedMillis / (1000 * 60 * 60))
                val timeFormatted = String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
                addCicloButton(containerCiclos, btnNuevoCiclo, timeFormatted)
                dialog.dismiss()

                // Nueva regla: Iniciar automáticamente el siguiente cronómetro
                val currentIndex = binding.containerElementos.indexOfChild(elementoView)
                var nextIndex = currentIndex + 1
                if (nextIndex >= binding.containerElementos.childCount) {
                    nextIndex = 0 // Volver al primer elemento de la lista
                }

                if (binding.containerElementos.childCount > 0) {
                    val nextElementoView = binding.containerElementos.getChildAt(nextIndex)
                    // Pequeño delay para asegurar que el diálogo actual se cierre antes de abrir el siguiente
                    binding.root.postDelayed({
                        showCronometroDialog(nextElementoView, true)
                    }, 100)
                }
            }
        }

        btnDetenerFinal.setOnClickListener {
            if (isRunning) {
                chronometer.stop()
                etDescripcionOriginal.setText(etDescripcionDialog.text)
                val elapsedMillis = SystemClock.elapsedRealtime() - chronometer.base
                val seconds = (elapsedMillis / 1000) % 60
                val minutes = (elapsedMillis / (1000 * 60)) % 60
                val hours = (elapsedMillis / (1000 * 60 * 60))
                val timeFormatted = String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
                addCicloButton(containerCiclos, btnNuevoCiclo, timeFormatted)
                dialog.dismiss()
                // No inicia el siguiente, simplemente vuelve a la pantalla
            }
        }
        
        dialog.setOnDismissListener {
            etDescripcionOriginal.setText(etDescripcionDialog.text)
        }
        
        dialog.show()

        if (startAutomatically) {
            iniciarCronometro()
        }
    }

    private fun addCicloButton(container: LinearLayout, btnNuevoCiclo: View, time: String) {
        val cicloView = layoutInflater.inflate(R.layout.item_ciclo_button, container, false)
        val tvTime = cicloView.findViewById<TextView>(R.id.textView_ciclo_time)
        val ivVideo = cicloView.findViewById<ImageView>(R.id.imageView_video_indicator)
        
        tvTime.text = time
        cicloView.setOnClickListener {
            showCicloOptions(container, cicloView, ivVideo)
        }
        
        val index = container.indexOfChild(btnNuevoCiclo)
        container.addView(cicloView, index)
    }

    private fun showCicloOptions(container: LinearLayout, cicloView: View, ivVideo: ImageView) {
        val options = arrayOf(
            getString(R.string.option_eliminar_ciclo),
            getString(R.string.option_grabar_video)
        )
        
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.popup_title_acciones)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> container.removeView(cicloView)
                    1 -> dispatchTakeVideoIntent(ivVideo)
                }
            }
            .show()
    }

    private fun dispatchTakeVideoIntent(ivVideo: ImageView) {
        val codigo = arguments?.getString("codigo") ?: "COD"
        val operacion = arguments?.getString("operacion") ?: "OPERACION"
        val fileName = "${codigo}${operacion}".replace(" ", "_")

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/TomaTiempos")
        }

        val videoUri: Uri? = requireContext().contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)

        currentVideoIndicator = ivVideo
        val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, videoUri)
        }
        videoLauncher.launch(intent)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}