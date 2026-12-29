package id.biz.mitraabadi.trader

import android.app.Activity
import android.app.AlertDialog
import android.app.PictureInPictureParams
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.animation.ObjectAnimator
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.View
import android.widget.*
import org.json.JSONObject
import java.util.concurrent.Executors

// Native owner dashboard for secure MT5 monitoring.

private class SparklineView(context:android.content.Context):View(context){
    private val values=ArrayList<Float>()
    private val line=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=Color.rgb(84,220,190);strokeWidth=4f;style=android.graphics.Paint.Style.STROKE;strokeCap=android.graphics.Paint.Cap.ROUND;strokeJoin=android.graphics.Paint.Join.ROUND}
    private val fill=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=Color.argb(35,84,220,190);style=android.graphics.Paint.Style.FILL}
    fun addValue(v:Float){if(v<=0f)return;if(values.isEmpty()||values.last()!=v)values.add(v);while(values.size>50)values.removeAt(0);invalidate()}
    override fun onDraw(canvas:android.graphics.Canvas){
        super.onDraw(canvas)
        if(values.size<2){val p=android.graphics.Paint(3).apply{color=Color.LTGRAY;textSize=25f};canvas.drawText("Mengumpulkan harga live…",12f,height/2f,p);return}
        val mn=values.minOrNull()?:0f;val mx=values.maxOrNull()?:mn;val range=(mx-mn).coerceAtLeast(0.0001f)
        val left=12f;val right=width-12f;val top=12f;val bottom=height-12f;val path=android.graphics.Path()
        values.forEachIndexed{i,v->val x=left+(right-left)*i/(values.size-1).toFloat();val y=bottom-(v-mn)/range*(bottom-top);if(i==0)path.moveTo(x,y)else path.lineTo(x,y)}
        val area=android.graphics.Path(path);area.lineTo(right,bottom);area.lineTo(left,bottom);area.close();canvas.drawPath(area,fill);canvas.drawPath(path,line)
    }
}

class MainActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var root: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var dataText: TextView
    private lateinit var riskText: TextView
    private lateinit var riskInput: EditText
    private lateinit var maxRiskInput: EditText
    private lateinit var dailyInput: EditText
    private lateinit var maxPosInput: EditText
    private lateinit var maxSpreadInput: EditText
    private lateinit var logText: TextView
    private lateinit var marketText: TextView
    private lateinit var analysisText: TextView
    private lateinit var eaSwitch: Switch
    private lateinit var masterSwitch: Switch
    private lateinit var priceChart: SparklineView
    private var syncingSwitches = false
    private lateinit var urlInput: EditText
    private lateinit var codeInput: EditText
    private var currentStatus = JSONObject()
    private var currentAccount = JSONObject()
    private val bg = Color.rgb(7, 16, 30)
    private val panel = Color.rgb(17, 31, 50)
    private val white = Color.rgb(242, 247, 255)
    private val muted = Color.rgb(154, 174, 200)
    private val blue = Color.rgb(79, 156, 255)
    private val green = Color.rgb(45, 205, 145)
    private val red = Color.rgb(246, 103, 126)
    private val amber = Color.rgb(255, 194, 77)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg; window.navigationBarColor = bg
        buildUi(); setContentView(root); refresh()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 40)
        root.postDelayed(object : Runnable {
            override fun run() { if (!isFinishing) { refresh(); root.postDelayed(this, 10000) } }
        }, 10000)
    }
    private fun buildUi() {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 22, 20, 12) }
        val brandRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        val logo = TextView(this).apply {
            text = "MA"; textSize = 22f; setTextColor(Color.WHITE); gravity = android.view.Gravity.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(38,115,220), Color.rgb(26,218,177))).apply { shape = GradientDrawable.OVAL }
            elevation = 10f
        }
        brandRow.addView(logo, LinearLayout.LayoutParams(58,58).apply { rightMargin = 14 })
        val brandTitles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brandTitles.addView(label("MITRA ABADI",22,white,true))
        brandTitles.addView(label("TRADER • MT5 COMMAND CENTER",10,muted,true))
        brandRow.addView(brandTitles, LinearLayout.LayoutParams(0,-2,1f))
        header.addView(brandRow)
        ObjectAnimator.ofFloat(logo, View.ROTATION, -5f, 5f, -5f).apply { duration = 2600; repeatCount = ObjectAnimator.INFINITE; interpolator = AccelerateDecelerateInterpolator(); start() }
        header.addView(label("EXNESS REAL • XAUUSDc",11,blue,true))
        statusText = label("● OFFLINE / DATA BELUM TERSEDIA",12,red,true); header.addView(statusText); root.addView(header)
        val scroll = ScrollView(this); val body = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(12,4,12,30) }
        scroll.addView(body); root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val overviewAnchor=section("RINGKASAN AKUN")
        body.addView(overviewAnchor)
        dataText = label("Saldo       —\nEquity      —\nProfit/Loss —\nFree Margin —\nMargin      —\nMargin Level—\n\nBelum ada data live. Pasangkan aplikasi dengan VPS.",15,white,false)
        card(body,dataText)
        val marketAnchor=section("HARGA LIVE XAUUSDc")
        body.addView(marketAnchor)
        marketText = label("Menunggu harga bid/ask dari MT5…",13,white,false)
        card(body,marketText)
        priceChart = SparklineView(this).apply { layoutParams=LinearLayout.LayoutParams(-1,112) }
        card(body,priceChart)
        body.addView(section("ANALISIS & ALASAN ROBOT MENUNGGU"))
        analysisText = label("Menunggu analisis live…",13,white,false)
        card(body,analysisText)
        body.addView(section("SISTEM & KONTROL"))
        addButton(body,"REFRESH DATA",blue) { refresh() }
        eaSwitch = addToggle(body,"EA AUTOMATIC ENTRY","ea_enabled",green)
        masterSwitch = addToggle(body,"MASTER TRADING GATE","master_gate_enabled",amber)
        val tradeAnchor=section("POSISI AKTIF & PENDING ORDER")
        body.addView(tradeAnchor)
        addButton(body,"POSISI & PENDING ORDER",blue) { showPositions() }
        addButton(body,"ORDER BUY / SELL XAUUSDc",green) { showOrderDialog() }
        addButton(body,"KELOLA TIKET: CLOSE / MODIFY / CANCEL",amber) { showManageDialog() }
        addButton(body,"RIWAYAT TRANSAKSI",blue) { loadHistory() }
        addButton(body,"LOG AKTIVITAS KONTROL",blue) { loadAudit() }
        val settingsAnchor=section("PARAMETER RISIKO AKTIF DI VPS")
        body.addView(settingsAnchor)
        riskText=label("Memuat parameter risiko...",13,white,false);card(body,riskText)
        riskInput=numericField("Risk per transaksi (%)","0.25")
        maxRiskInput=numericField("Batas total risiko (%)","1.0")
        dailyInput=numericField("Batas rugi harian (%)","10")
        maxPosInput=numericField("Maksimum posisi (1–2)","1",false)
        maxSpreadInput=numericField("Batas spread (50–200 points)","120",false)
        body.addView(riskInput,marginParams());body.addView(maxRiskInput,marginParams())
        body.addView(dailyInput,marginParams());body.addView(maxPosInput,marginParams())
        body.addView(maxSpreadInput,marginParams())
        addButton(body,"SIMPAN PARAMETER RISIKO",amber) { saveRiskSettings() }
        addButton(body,"AKTIFKAN ROBOT MELAYANG",green) { enableOverlay() }
        addButton(body,"GAMBAR-DALAM-GAMBAR",amber) { enterPip() }
        body.addView(section("PAIRING VPS"))
        val cfg=SecretStore.loadConfig(this)
        urlInput=EditText(this).apply { setText(cfg?.baseUrl ?: ApiClient.defaultUrl()); hint="https://alamat-api"; setHintTextColor(muted); setTextColor(white); setSingleLine(true); setPadding(14,12,14,12); setBackgroundColor(panel) }
        codeInput=EditText(this).apply { hint="Kode pairing awal (bukan password MT5)"; setHintTextColor(muted); setTextColor(white); setSingleLine(true); inputType=129; setPadding(14,12,14,12); setBackgroundColor(panel) }
        body.addView(urlInput,marginParams()); body.addView(codeInput,marginParams())
        addButton(body,"PAIRING AMAN & UJI KONEKSI",blue) {
            val base=urlInput.text.toString().trim(); val code=codeInput.text.toString().trim()
            if(code.isBlank()){alert("Pairing","Masukkan kode pairing yang diterbitkan untuk pemilik.");return@addButton}
            io.execute { try {
                val session=ApiClient.pair(base,code); SecretStore.saveConfig(this,base,session)
                runOnUiThread { codeInput.setText(""); Toast.makeText(this,"Perangkat berhasil dipasangkan",Toast.LENGTH_SHORT).show(); refresh() }
            } catch(e:Exception){runOnUiThread{alert("Pairing gagal",e.message?:"Bridge belum tersedia")}} }
        }
        body.addView(section("STATUS TERAKHIR"))
        logText=label("Belum ada koneksi.",12,muted,false); card(body,logText)
        body.addView(label("Kontrol entry hanya aktif setelah EA mengonfirmasi integrasi. Semua pengaman SL/TP, daily loss, spread, dan margin tetap berlaku. Tombol gerbang aplikasi tidak mengubah sakelar global Algo Trading MT5.",11,amber,false))
        val nav=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=android.view.Gravity.CENTER; setPadding(6,6,6,6); background=GradientDrawable().apply{setColor(Color.rgb(10,22,39));setStroke(1,Color.argb(65,115,160,205))} }
        val items=listOf("HOME" to overviewAnchor,"MARKET" to marketAnchor,"TRADE" to tradeAnchor,"SETTING" to settingsAnchor)
        for((name,target) in items){
            val item=TextView(this).apply { text=name; textSize=10f; gravity=android.view.Gravity.CENTER; setTextColor(Color.rgb(190,213,235)); typeface=android.graphics.Typeface.DEFAULT_BOLD; setPadding(4,12,4,12); setOnClickListener{scroll.post{scroll.smoothScrollTo(0,target.top)}} }
            nav.addView(item,LinearLayout.LayoutParams(0,-2,1f))
        }
        root.addView(nav,LinearLayout.LayoutParams(-1,-2))
    }
    private fun refresh() {
        if(SecretStore.loadConfig(this)==null){statusText.text="● OFFLINE • BELUM DIPASANGKAN";statusText.setTextColor(red);return}
        io.execute { try {
            val s=ApiClient.request(this,"/v1/status"); val a=ApiClient.request(this,"/v1/account")
            currentStatus=s; currentAccount=a
            runOnUiThread {
                val online=s.optBoolean("connected")&&!s.optBoolean("stale")
                statusText.text=if(online) "● TERHUBUNG • DATA LIVE" else "● OFFLINE / DATA KEDALUWARSA"
                statusText.setTextColor(if(online) green else red)
                syncingSwitches=true
                eaSwitch.isChecked=s.optBoolean("eaEnabled")
                masterSwitch.isChecked=s.optBoolean("masterGateEnabled")
                syncingSwitches=false
                dataText.text="Saldo       "+fmt(a,"balance")+" "+a.optString("currency","")+
                    "\nEquity      "+fmt(a,"equity")+
                    "\nProfit/Loss "+fmt(a,"profit")+
                    "\nFree Margin "+fmt(a,"freeMargin")+
                    "\nMargin      "+fmt(a,"margin")+
                    "\nMargin Level "+fmt(a,"marginLevel")+"%"+
                    "\n\nPosisi: "+(a.optJSONArray("positions")?.length()?:0)+
                    " • Pending: "+(a.optJSONArray("orders")?.length()?:0)
                val market=a.optJSONObject("market")
                if(market!=null){
                    val spread=market.optInt("spreadPoints",0)
                    val max=market.optInt("maxSpreadPoints",0)
                    val bid=market.optDouble("bid",0.0)
                    val ask=market.optDouble("ask",0.0)
                    marketText.text="BID   "+bid+"\nASK   "+ask+
                        "\nSPREAD   "+spread+" points / batas "+max+
                        "\nUsia quote   "+market.optString("tickAgeSeconds","—")+" detik"
                    if(bid>0) priceChart.addValue(bid.toFloat())
                    analysisText.text=when(market.optString("entryBlockReason","UNKNOWN")){
                        "SPREAD_TOO_HIGH" -> "ENTRY DITAHAN • SPREAD TERLALU TINGGI\nSpread "+spread+" points melewati batas "+max+". Robot menunggu spread turun; batas tidak dinaikkan otomatis."
                        "ALGO_TRADING_DISABLED" -> "ENTRY DITAHAN • ALGO TRADING MT5 OFF\nIzin trading otomatis terminal belum aktif."
                        "MT5_DISCONNECTED" -> "ENTRY DITAHAN • MT5 TERPUTUS\nMenunggu koneksi terminal pulih."
                        "NO_FRESH_QUOTE" -> "ENTRY DITAHAN • QUOTE TIDAK FRESH\nMenunggu tick harga terbaru."
                        else -> "MENUNGGU SINYAL STRATEGI VALID\nEMA crossover dan RSI pada M15; konfirmasi minimal 6/8 timeframe termasuk H4 dan D1; filter berita USD, spread, margin, serta batas risiko tetap berlaku."
                    }
                } else {
                    marketText.text="Data bid/ask belum tersedia."
                    analysisText.text="Belum menerima analisis pasar dari VPS."
                }
                val risk=s.optJSONObject("risk")
                riskText.text=if(risk!=null) "Live orders: " + (if(risk.optBoolean("enableLiveOrders"))"ON" else "OFF") +
                    "\nRisk/trade: " + risk.optDouble("riskPct",0.0) + "%" +
                    "\nBatas risk: " + risk.optDouble("maxRiskPct",0.0) + "%" +
                    "\nDaily stop: " + risk.optDouble("dailyStopPct",0.0) + "%" +
                    "\nMaks. posisi: " + risk.optInt("maxPositions",0) +
                    "\nMaks. spread: " + risk.optInt("maxSpread",0) + " points"
                    else "Parameter risiko belum tersedia dari VPS."
                if(risk!=null){
                    if(!riskInput.hasFocus())riskInput.setText(risk.opt("riskPct").toString())
                    if(!maxRiskInput.hasFocus())maxRiskInput.setText(risk.opt("maxRiskPct").toString())
                    if(!dailyInput.hasFocus())dailyInput.setText(risk.opt("dailyStopPct").toString())
                    if(!maxPosInput.hasFocus())maxPosInput.setText(risk.opt("maxPositions").toString())
                    if(!maxSpreadInput.hasFocus())maxSpreadInput.setText(risk.opt("maxSpread").toString())
                }
                logText.text="VPS: ${s.optString("vps","—")}\nMT5: ${s.optString("mt5","—")}\nBroker: ${s.optString("broker","—")}\nEA: ${s.optString("ea","—")}\nAlgo Trading MT5: ${if(s.optBoolean("algoTrading"))"Diizinkan" else "Tidak diizinkan"}\nRisk guard: ${if(s.optBoolean("dailyLossLocked"))"TERKUNCI" else "Status normal / menunggu"}\nUpdate: ${s.optString("updatedAt","—")}"
            }
        } catch(e:Exception){runOnUiThread{statusText.text="● OFFLINE • ${e.message}";statusText.setTextColor(red);logText.text="Tidak ada data live. Data contoh tidak ditampilkan."}} }
    }
    private fun addToggle(parent:LinearLayout,title:String,name:String,color:Int):Switch {
        val holder=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL;setPadding(14,10,14,10)
            background=GradientDrawable().apply{setColor(panel);cornerRadius=18f;setStroke(1,Color.argb(55,150,180,220))}
        }
        val sw=Switch(this).apply {
            text=title;textSize=13f;setTextColor(white)
            setOnCheckedChangeListener { _, checked ->
                val key=if(name=="ea_enabled")"eaEnabled" else "masterGateEnabled"
                if(!syncingSwitches && currentStatus.optBoolean(key)!=checked)
                    confirmControl(name,currentStatus.optBoolean(key))
            }
        }
        holder.addView(sw)
        holder.addView(label(if(name=="ea_enabled")"Mengizinkan robot mencari entry otomatis saat sinyal valid." else "Gerbang izin entry utama dari VPS. OFF menghentikan entry baru.",10,muted,false))
        parent.addView(holder,marginParams())
        return sw
    }
    private fun numericField(hintText:String,defaultText:String,decimal:Boolean=true)=EditText(this).apply{
        hint=hintText;setHintTextColor(muted);setTextColor(white);setSingleLine(true);setText(defaultText)
        inputType=android.text.InputType.TYPE_CLASS_NUMBER or (if(decimal) android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL else 0)
        setPadding(14,12,14,12);setBackgroundColor(panel)
    }
    private fun saveRiskSettings(){
        try{
            val r=riskInput.text.toString().toDouble()
            val m=maxRiskInput.text.toString().toDouble()
            val d=dailyInput.text.toString().toDouble()
            val n=maxPosInput.text.toString().toInt()
            val s=maxSpreadInput.text.toString().toInt()
            if(r !in 0.05..0.5 || m<r || m>1.0 || d !in 1.0..10.0 || n !in 1..2 || s !in 50..200){
                alert("Nilai di luar batas aman","Risk 0,05–0,50%; total risiko maksimal 1%; daily stop 1–10%; posisi 1–2; spread 50–200 points.");return
            }
            AlertDialog.Builder(this).setTitle("Konfirmasi perubahan risiko")
                .setMessage("Terapkan Risk "+r+"%, batas total "+m+"%, daily stop "+d+"%, maksimum "+n+" posisi, spread "+s+" points? Perubahan diterapkan oleh EA saat tick berikutnya.")
                .setNegativeButton("Batal",null).setPositiveButton("Terapkan"){_,_->io.execute{try{
                    val body=JSONObject().put("riskPct",r).put("maxRiskPct",m).put("dailyStopPct",d).put("maxPositions",n).put("maxSpread",s).put("confirm",true)
                    ApiClient.request(this,"/v1/settings","POST",body)
                    runOnUiThread{Toast.makeText(this,"Pengaturan diterima; menunggu sinkronisasi VPS",Toast.LENGTH_LONG).show();refresh()}
                }catch(e:Exception){runOnUiThread{alert("Gagal menyimpan",e.message?:"API tidak tersedia")}}}}.show()
        }catch(e:Exception){alert("Periksa input","Semua parameter harus berupa angka yang valid.")}
    }
    private fun fmt(o:JSONObject,k:String)=if(o.has(k)&&!o.isNull(k)) o.opt(k).toString() else "—"
    private fun confirmControl(name:String,enabled:Boolean){
        if(!currentStatus.optBoolean("controlsReady",false)){alert("Kontrol belum aktif","EA belum mengonfirmasi integrasi kontrol. Tidak ada perubahan trading yang dikirim.");return}
        AlertDialog.Builder(this).setTitle("Konfirmasi tindakan").setMessage("Ubah $name menjadi ${if(enabled)"OFF" else "ON"}? Semua pengaman risiko tetap aktif.")
            .setNegativeButton("Batal",null).setPositiveButton("Konfirmasi"){_,_->io.execute{try{
                ApiClient.request(this,"/v1/control","POST",JSONObject().put("name",name).put("enabled",!enabled).put("confirm",true))
                runOnUiThread{Toast.makeText(this,"Perintah diterima",Toast.LENGTH_SHORT).show();refresh()}
            }catch(e:Exception){runOnUiThread{alert("Kontrol gagal",e.message?:"API tidak tersedia")}}}}.show()
    }
    private fun showOrderDialog(){
        if(!currentStatus.optBoolean("connected")||currentStatus.optBoolean("stale")||!currentStatus.optBoolean("controlsReady")){
            alert("MT5 belum siap","Order ditolak sebelum dikirim: koneksi MT5/EA belum terverifikasi live.");return
        }
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(22,8,22,4)}
        val side=Spinner(this).apply{adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,listOf("BUY","SELL"))}
        val volume=numericField("Volume lot (ikuti minimum broker)","0.01")
        val sl=numericField("Stop Loss — harga XAUUSDc","")
        val tp=numericField("Take Profit — harga XAUUSDc","")
        box.addView(label("SYMBOL XAUUSDc • AKUN REAL",12,blue,true))
        box.addView(side,marginParams());box.addView(volume,marginParams());box.addView(sl,marginParams());box.addView(tp,marginParams())
        box.addView(label("Wajib isi SL dan TP. VPS/EA akan memvalidasi volume broker, spread, margin, daily stop, batas risiko dan status gerbang sebelum order dikirim.",11,amber,false))
        AlertDialog.Builder(this).setTitle("ORDER MT5 REAL").setView(box)
            .setNegativeButton("Batal",null).setPositiveButton("LANJUT KONFIRMASI"){_,_->
                val v=volume.text.toString().toDoubleOrNull();val stop=sl.text.toString().toDoubleOrNull();val take=tp.text.toString().toDoubleOrNull()
                if(v==null||stop==null||take==null||v<=0||stop<=0||take<=0){alert("Input tidak valid","Volume, SL, dan TP wajib berupa angka positif.");return@setPositiveButton}
                val action=side.selectedItem.toString()
                AlertDialog.Builder(this).setTitle("KONFIRMASI ORDER REAL")
                    .setMessage("$action XAUUSDc • $v lot\nSL: $stop\nTP: $take\n\nPerintah akan dikirim ke MT5. Order hanya dinyatakan berhasil setelah EA mengirim konfirmasi eksekusi.")
                    .setNegativeButton("Batal",null).setPositiveButton("KIRIM KE MT5"){_,_->sendMobileCommand(JSONObject().put("action",action).put("symbol","XAUUSDc").put("volume",v).put("sl",stop).put("tp",take))}
                    .show()
            }.show()
    }
    private fun showManageDialog(){
        if(!currentStatus.optBoolean("connected")||currentStatus.optBoolean("stale")||!currentStatus.optBoolean("controlsReady")){
            alert("MT5 belum siap","Perintah pengelolaan ditahan karena koneksi MT5/EA belum terverifikasi.");return
        }
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(22,8,22,4)}
        val action=Spinner(this).apply{adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,listOf("CLOSE posisi","MODIFY SL/TP posisi","CANCEL pending order"))}
        val ticket=numericField("Ticket MT5","",false)
        val sl=numericField("SL baru (khusus MODIFY)","")
        val tp=numericField("TP baru (khusus MODIFY)","")
        box.addView(action,marginParams());box.addView(ticket,marginParams());box.addView(sl,marginParams());box.addView(tp,marginParams())
        AlertDialog.Builder(this).setTitle("KELOLA TIKET MT5").setView(box)
            .setNegativeButton("Batal",null).setPositiveButton("LANJUT KONFIRMASI"){_,_->
                val t=ticket.text.toString().toLongOrNull()
                if(t==null||t<=0){alert("Ticket tidak valid","Masukkan nomor ticket MT5 yang benar.");return@setPositiveButton}
                val selected=action.selectedItemPosition
                val verb=when(selected){0->"CLOSE";1->"MODIFY";else->"CANCEL"}
                val body=JSONObject().put("action",verb).put("ticket",t).put("symbol","XAUUSDc")
                if(verb=="MODIFY"){
                    val stop=sl.text.toString().toDoubleOrNull();val take=tp.text.toString().toDoubleOrNull()
                    if(stop==null||take==null||stop<=0||take<=0){alert("SL/TP tidak valid","SL dan TP baru wajib angka positif.");return@setPositiveButton}
                    body.put("sl",stop).put("tp",take)
                }
                AlertDialog.Builder(this).setTitle("KONFIRMASI $verb")
                    .setMessage("Kirim perintah $verb untuk ticket $t ke MT5 real?")
                    .setNegativeButton("Batal",null).setPositiveButton("KIRIM"){_,_->sendMobileCommand(body)}.show()
            }.show()
    }
    private fun sendMobileCommand(payload:JSONObject){
        if(!currentStatus.optBoolean("connected")||currentStatus.optBoolean("stale")||!currentStatus.optBoolean("controlsReady")){
            alert("Perintah dibatalkan","Koneksi MT5 tidak lagi fresh. Tidak ada perintah dikirim.");return
        }
        io.execute{
            try{
                val id=java.util.UUID.randomUUID().toString()
                payload.put("id",id).put("confirm",true)
                val queued=ApiClient.request(this,"/v1/commands","POST",payload)
                if(!queued.optBoolean("accepted"))throw IllegalStateException("Server tidak menerima perintah")
                runOnUiThread{alert("PERINTAH DITERIMA VPS","ID $id\nStatus: antrean. Menunggu konfirmasi dari EA/MT5; ini belum berarti order berhasil.")}
                var last=JSONObject().put("status","QUEUED")
                val until=System.currentTimeMillis()+50000
                while(System.currentTimeMillis()<until){
                    Thread.sleep(2000)
                    last=ApiClient.request(this,"/v1/commands/$id")
                    val state=last.optString("status","UNKNOWN").uppercase()
                    if(state=="SUCCESS"||state=="FAILED"||state=="REJECTED"){
                        val message="ID $id\nStatus MT5: $state\nTicket: ${last.optLong("ticket",0)}\nDetail: ${last.optString("detail","—")}"
                        runOnUiThread{alert(if(state=="SUCCESS")"EKSEKUSI DIKONFIRMASI MT5" else "PERINTAH TIDAK DIEKSEKUSI",message);refresh()}
                        return@execute
                    }
                }
                runOnUiThread{alert("MENUNGGU KONFIRMASI MT5","ID $id\nStatus terakhir: ${last.optString("status","UNKNOWN")}\nBelum ada bukti eksekusi. Jangan kirim ulang sebelum memeriksa status perintah.")}
            }catch(e:Exception){runOnUiThread{alert("PERINTAH GAGAL",e.message?:"API/VPS tidak tersedia. Tidak ada status sukses yang diasumsikan.")}}
        }
    }
    private fun showPositions(){
        val arr=currentAccount.optJSONArray("positions")
        val positions=if(arr==null||arr.length()==0)"Tidak ada posisi live." else (0 until arr.length()).joinToString("\n\n"){i->
            val p=arr.getJSONObject(i)
            p.optString("symbol")+" • "+p.optString("type")+" • "+p.optString("volume")+" lot\nTicket "+p.optString("ticket")+" • Open "+p.optString("openPrice")+"\nSL "+p.optString("sl")+" • TP "+p.optString("tp")+" • P/L "+p.optString("profit")
        }
        val pending=currentAccount.optJSONArray("orders")
        val orders=if(pending==null||pending.length()==0)"Tidak ada pending order." else (0 until pending.length()).joinToString("\n\n"){i->
            val o=pending.getJSONObject(i)
            o.optString("symbol")+" • tipe "+o.optString("type")+" • "+o.optString("volume")+" lot\nTicket "+o.optString("ticket")+" • Harga "+o.optString("openPrice")+"\nSL "+o.optString("sl")+" • TP "+o.optString("tp")
        }
        alert("POSISI & PENDING ORDER","POSISI TERBUKA\n"+positions+"\n\nPENDING ORDER\n"+orders)
    }
    private fun loadHistory(){io.execute{try{val h=ApiClient.request(this,"/v1/history");runOnUiThread{alert("RIWAYAT 30 HARI",h.optJSONArray("deals")?.toString(2)?:"Belum ada riwayat.")}}catch(e:Exception){runOnUiThread{alert("Riwayat",e.message?:"Bridge offline")}}}}
    private fun loadAudit(){io.execute{try{val h=ApiClient.request(this,"/v1/audit");runOnUiThread{alert("AUDIT KONTROL",h.optJSONArray("events")?.toString(2)?:"Belum ada aktivitas.")}}catch(e:Exception){runOnUiThread{alert("Audit",e.message?:"Bridge offline")}}}}
    private fun enableOverlay(){
        if(!Settings.canDrawOverlays(this)){startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")));return}
        startForegroundService(Intent(this,FloatingRobotService::class.java));Toast.makeText(this,"Robot melayang aktif",Toast.LENGTH_SHORT).show()
    }
    private fun enterPip(){if(Build.VERSION.SDK_INT>=26)try{enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16,9)).build())}catch(e:Exception){alert("PiP",e.message?:"Tidak didukung")}}
    private fun section(s:String)=label(s,12,amber,true).apply{setPadding(4,18,4,8);letterSpacing=0.08f}
    private fun label(s:String,size:Int,color:Int,bold:Boolean)=TextView(this).apply{text=s;textSize=size.toFloat();setTextColor(color);if(bold)setTypeface(null,android.graphics.Typeface.BOLD);setPadding(2,5,2,5)}
    private fun card(parent:LinearLayout,child:View){val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(16,14,16,14);background=GradientDrawable().apply{setColor(panel);cornerRadius=20f;setStroke(1,Color.argb(45,140,175,215))};elevation=3f};box.addView(child);parent.addView(box,marginParams())}
    private fun addButton(parent:LinearLayout,text:String,color:Int,action:()->Unit){val b=Button(this).apply{this.text=text;setTextColor(Color.rgb(5,15,25));background=GradientDrawable().apply{setColor(color);cornerRadius=18f};isAllCaps=false;textSize=12f;typeface=android.graphics.Typeface.DEFAULT_BOLD;setPadding(12,8,12,8);setOnClickListener{action()}};parent.addView(b,marginParams())}
    private fun marginParams()=LinearLayout.LayoutParams(-1,-2).apply{setMargins(0,5,0,5)}
    private fun alert(t:String,m:String){AlertDialog.Builder(this).setTitle(t).setMessage(m).setPositiveButton("Tutup",null).show()}
    override fun onDestroy(){super.onDestroy();io.shutdownNow()}
}
