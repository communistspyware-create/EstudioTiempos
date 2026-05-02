package com.example.estudiotiempos

import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.navigation.fragment.findNavController
import com.example.estudiotiempos.databinding.FragmentSecondBinding
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A simple [Fragment] subclass as the second destination in the navigation.
 */
class SecondFragment : Fragment() {

    private var _binding: FragmentSecondBinding? = null

    // This property is only valid between onCreateView and
    // onDestroyView.
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentSecondBinding.inflate(inflater, container, false)
        return binding.root

    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val sectores = resources.getStringArray(R.array.sectores_array)
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, sectores)
        binding.autoCompleteSector.setAdapter(adapter)

        val analistas = arrayOf("M. GUTIERREZ", "R. CARLINI", "R. OVIEDO", "V. SALIS", "L.CORONEL")
        val adapterAnalistas = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, analistas)
        binding.autoCompleteAnalista.setAdapter(adapterAnalistas)

        // Autocompletar la fecha actual
        val currentDate = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
        binding.editTextFecha.setText(currentDate)

        binding.buttonCrearEstudio.setOnClickListener {
            if (validarCampos()) {
                val sector = binding.autoCompleteSector.text.toString()
                val puesto = binding.editTextPuesto.text.toString()
                val fecha = binding.editTextFecha.text.toString()
                val operacion = binding.editTextOperacion.text.toString()
                val operario = binding.editTextNombreOperario.text.toString()
                val cantidadOperarios = binding.editTextCantidadOperarios.text.toString()
                val experiencia = binding.editTextExperiencia.text.toString()
                val pieza = binding.editTextNombrePieza.text.toString()
                val codigo = binding.editTextCodigoMainero.text.toString()
                val analista = binding.autoCompleteAnalista.text.toString()

                guardarRelevamiento(sector, operacion, codigo, pieza, fecha, puesto, operario, experiencia, analista, cantidadOperarios)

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
                findNavController().navigate(R.id.action_SecondFragment_to_ThirdFragment, bundle)
            }
        }
    }

    private fun guardarRelevamiento(sector: String, operacion: String, codigo: String, pieza: String, fecha: String, puesto: String, operario: String, experiencia: String, analista: String, cantidadOperarios: String) {
        val fileName = "relevamiento_${codigo}_${pieza}_${fecha.replace("/", "-")}.xml"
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

    private fun validarCampos(): Boolean {
        var esValido = true
        val errorVacio = getString(R.string.error_campo_vacio)
        val errorCodigo = getString(R.string.error_codigo_invalido)
        var mensajeMostrado = false

        // Lista de pares (Layout, EditText) para validar
        val campos = listOf(
            binding.layoutSector to binding.autoCompleteSector,
            binding.layoutPuesto to binding.editTextPuesto,
            binding.layoutFecha to binding.editTextFecha,
            binding.layoutOperacion to binding.editTextOperacion,
            binding.layoutNombreOperario to binding.editTextNombreOperario,
            binding.layoutCantidadOperarios to binding.editTextCantidadOperarios,
            binding.layoutExperiencia to binding.editTextExperiencia,
            binding.layoutNombrePieza to binding.editTextNombrePieza,
            binding.layoutCodigoMainero to binding.editTextCodigoMainero,
            binding.layoutAnalista to binding.autoCompleteAnalista
        )

        for ((layout, editText) in campos) {
            val texto = editText.text.toString().trim()
            if (texto.isEmpty()) {
                esValido = false
                if (!mensajeMostrado) {
                    layout.error = errorVacio
                    mensajeMostrado = true
                } else {
                    layout.error = " "
                }
            } else if (layout == binding.layoutCodigoMainero && texto.length != 8) {
                esValido = false
                // Siempre mostramos este error específico independientemente de los otros
                layout.error = errorCodigo
            } else {
                layout.error = null
            }
        }

        return esValido
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}