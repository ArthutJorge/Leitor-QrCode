package com.example.pmdfinalproject

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.example.pmdfinalproject.databinding.ActivityMainBinding
import com.example.pmdfinalproject.databinding.CustomListItemBinding
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.zxing.integration.android.IntentIntegrator
import com.google.zxing.integration.android.IntentResult
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var integrator: IntentIntegrator
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var client: OkHttpClient
    private var qrCodeString: String = "" // deixar como atributo para poder acessar ela em outras funções

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Iniciar o integrador de QR code
        integrator = IntentIntegrator(this)
        integrator.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
        integrator.setPrompt("Aponte para um QR code")
        integrator.setCameraId(0)
        integrator.setBeepEnabled(false)
        integrator.setBarcodeImageEnabled(true)
        integrator.setOrientationLocked(false)

        binding.imgLerQrCode.setOnClickListener {
            integrator.initiateScan() // inicia a leitura do qr code
        }

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        client = OkHttpClient()

        binding.btnCarregarDados.setOnClickListener {
            fetchLocations() // carrega dados da API
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val result: IntentResult? = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (result != null) {
            if (result.contents == null) {
                Toast.makeText(this, "Cancelado", Toast.LENGTH_LONG).show()
            } else {
                qrCodeString = result.contents
                binding.lbRA.text = "RA: $qrCodeString"
                Log.d("QRCode", "QR Code Scanned: $qrCodeString")
                getLocation()
            }
        }
    }

    private fun getLocation() {
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) !=
            PackageManager.PERMISSION_GRANTED && ActivityCompat.
            checkSelfPermission(this, Manifest.permission.
            ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ), 1
            )
            return
        }

        fusedLocationClient.lastLocation.addOnSuccessListener { location: Location? ->
            location?.let {
                val latitude = it.latitude
                val longitude = it.longitude
                binding.lbLatitude.text = "Latitude: ${latitude.toString()}"
                binding.lbLongitude.text = "Longitude: ${longitude.toString()}"
                postLocationData(qrCodeString, latitude, longitude) // Chamada para realizar o POST
            }
        }
    }

    private fun fetchLocations() {
        val request: Request = Request.Builder()
            .url("https://www.slmm.com.br/pdm/api/pdm")
            .get()
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e("LOF", e.message.toString())
                runOnUiThread {
                    Toast.makeText(
                        this@MainActivity,
                        "Falha no get",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val body = response.body!!.string()

                val jsonArray = JSONArray(body)
                val locationList = mutableListOf<String>()
                for (i in 0 until jsonArray.length()) {
                    val location = jsonArray.getJSONObject(i)
                    var ra = location.getString("ra")
                    val latitude = location.getDouble("latitude")
                    val longitude = location.getDouble("longitude")
                    // Corrigir a formatação dos dados adicionados à lista
                    locationList.add("RA: $ra\nLatitude: $latitude\nLongitude: $longitude")
                }

                runOnUiThread { // estilização do list view personalizado
                    val adapter = object : ArrayAdapter<String>(
                        this@MainActivity,
                        R.layout.custom_list_item,
                        locationList
                    ) {
                        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                            val binding: CustomListItemBinding
                            val view: View

                            if (convertView == null) {
                                val inflater = LayoutInflater.from(context)
                                binding = CustomListItemBinding.inflate(inflater, parent, false)
                                view = binding.root
                                view.tag = binding
                            } else {
                                view = convertView
                                binding = view.tag as CustomListItemBinding
                            }

                            if (position % 2 == 0) { // alterna entre duas cores
                                view.setBackgroundColor(Color.parseColor("#268440"))
                            } else {
                                view.setBackgroundColor(Color.parseColor("#1E6C34"))
                            }

                            val locationData = getItem(position)
                            val ra = locationData?.split("\n")?.get(0) ?: ""
                            val coordinates = locationData?.substringAfter("Latitude:") ?: ""
                            binding.textViewRA.text = ra
                            binding.textViewCoordinates.text = "Latitude: $coordinates"
                            binding.imageViewLocation.setImageResource(R.drawable.location)

                            return view
                        }
                    }
                    binding.listView.adapter = adapter
                }
            }
        })
    }

    private fun postLocationData(ra: String, latitude: Double, longitude: Double) {
        val json = JSONObject()
        json.put("ra", ra)
        json.put("latitude", latitude)
        json.put("longitude", longitude)

        val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
        val request: Request = Request.Builder()
            .url("https://www.slmm.com.br/pdm/api/pdm") // URL do endpoint de POST
            .post(body)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "Erro ao enviar dados: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (response.isSuccessful) {
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, "Dados enviados com sucesso!", Toast.LENGTH_LONG).show()
                    }
                } else {
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, "Erro ao enviar dados: ${response.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        })
    }
}
