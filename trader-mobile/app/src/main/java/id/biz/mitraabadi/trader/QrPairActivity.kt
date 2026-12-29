package id.biz.mitraabadi.trader

import androidx.activity.ComponentActivity
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class QrPairActivity:ComponentActivity(){
    private lateinit var preview:PreviewView
    private lateinit var scanner:BarcodeScanner
    private lateinit var cameraPermissionLauncher:ActivityResultLauncher<String>
    private val executor=Executors.newSingleThreadExecutor()
    private val finished=AtomicBoolean(false)
    private var cameraProvider:ProcessCameraProvider?=null
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.statusBarColor=Color.rgb(7,16,30);window.navigationBarColor=Color.rgb(7,16,30)
        val root=FrameLayout(this).apply{setBackgroundColor(Color.rgb(7,16,30))}
        preview=PreviewView(this).apply{scaleType=PreviewView.ScaleType.FILL_CENTER}
        root.addView(preview,FrameLayout.LayoutParams(-1,-1))
        val close=TextView(this).apply{text="TUTUP";textSize=13f;setTextColor(Color.WHITE);typeface=Typeface.DEFAULT_BOLD;gravity=Gravity.CENTER;setPadding(18,12,18,12);background=GradientDrawable().apply{cornerRadius=24f;setColor(0xCC10243B.toInt())};setOnClickListener{finish()}}
        root.addView(close,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.END).apply{topMargin=24;rightMargin=20})
        val hint=TextView(this).apply{text="Arahkan kamera ke QR pairing Mitra Abadi. Kode hanya dibaca di perangkat ini.";textSize=14f;setTextColor(Color.WHITE);gravity=Gravity.CENTER;setPadding(18,16,18,16);background=GradientDrawable().apply{cornerRadius=22f;setColor(0xDD10243B.toInt())}}
        root.addView(hint,FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM).apply{leftMargin=18;rightMargin=18;bottomMargin=28})
        setContentView(root)
        cameraPermissionLauncher=registerForActivityResult(ActivityResultContracts.RequestPermission()){granted->if(granted)startCamera() else {Toast.makeText(this,"Izin kamera diperlukan untuk scan QR.",Toast.LENGTH_LONG).show();finish()}}
        val options=BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        scanner=BarcodeScanning.getClient(options)
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)startCamera() else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }
    private fun startCamera(){
        val future=ProcessCameraProvider.getInstance(this)
        future.addListener({
            try{
                val provider=future.get();cameraProvider=provider
                val previewUseCase=Preview.Builder().build().also{it.setSurfaceProvider(preview.surfaceProvider)}
                val analysis=ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                analysis.setAnalyzer(executor){proxy->
                    val image=proxy.image
                    if(image==null){proxy.close()}else{
                        val input=InputImage.fromMediaImage(image,proxy.imageInfo.rotationDegrees)
                        scanner.process(input).addOnSuccessListener{codes->
                            val raw=codes.firstOrNull{!it.rawValue.isNullOrBlank()}?.rawValue
                            if(!raw.isNullOrBlank()&&finished.compareAndSet(false,true)){
                                val code=try{val obj=JSONObject(raw);obj.optString("code",obj.optString("pair_code",obj.optString("pairing_code",raw)))}catch(_:Exception){raw}
                                runOnUiThread{if(code.isNotBlank()){setResult(RESULT_OK,Intent().putExtra("pair_code",code.trim()));finish()}else{finished.set(false)}}
                            }
                        }.addOnFailureListener{ }.addOnCompleteListener{proxy.close()}
                    }
                }
                provider.unbindAll();provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,previewUseCase,analysis)
            }catch(e:Exception){runOnUiThread{Toast.makeText(this,"Kamera tidak dapat dibuka: ${e.message}",Toast.LENGTH_LONG).show();finish()}}
        },ContextCompat.getMainExecutor(this))
    }
    override fun onDestroy(){cameraProvider?.unbindAll();if(::scanner.isInitialized)scanner.close();executor.shutdown();super.onDestroy()}
}