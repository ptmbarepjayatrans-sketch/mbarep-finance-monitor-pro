package id.biz.mitraabadi.trader

import android.app.Activity
import android.app.AlertDialog
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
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
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import org.json.JSONObject
import java.util.concurrent.Executors

// Native owner dashboard for secure MT5 monitoring.

private data class CandleBar(val time:Long,val open:Double,val high:Double,val low:Double,val close:Double)
private class CandleChartView(context:android.content.Context):View(context){
    private val bars=ArrayList<CandleBar>()
    private var visibleBars=64
    private var scrollBack=0
    private var crosshairIndex=-1
    private val grid=android.graphics.Paint(3).apply{color=Color.argb(45,150,175,205);strokeWidth=1f}
    private val wick=android.graphics.Paint(3).apply{strokeWidth=2f;strokeCap=android.graphics.Paint.Cap.ROUND}
    private val body=android.graphics.Paint(3).apply{style=android.graphics.Paint.Style.FILL}
    private val text=android.graphics.Paint(3).apply{color=Color.rgb(165,184,207);textSize=22f}
    private val timeText=android.graphics.Paint(3).apply{color=Color.rgb(125,148,176);textSize=17f}
    private val priceLine=android.graphics.Paint(3).apply{color=Color.argb(190,73,170,255);strokeWidth=1.5f;pathEffect=android.graphics.DashPathEffect(floatArrayOf(8f,6f),0f)}
    private val ema20Paint=android.graphics.Paint(3).apply{color=Color.rgb(255,194,77);strokeWidth=2.5f;style=android.graphics.Paint.Style.STROKE;strokeCap=android.graphics.Paint.Cap.ROUND;strokeJoin=android.graphics.Paint.Join.ROUND}
    private val ema50Paint=android.graphics.Paint(3).apply{color=Color.rgb(82,173,255);strokeWidth=2.5f;style=android.graphics.Paint.Style.STROKE;strokeCap=android.graphics.Paint.Cap.ROUND;strokeJoin=android.graphics.Paint.Join.ROUND}
    private val bollingerPaint=android.graphics.Paint(3).apply{color=Color.rgb(185,132,255);strokeWidth=1.6f;style=android.graphics.Paint.Style.STROKE;pathEffect=android.graphics.DashPathEffect(floatArrayOf(6f,5f),0f)}
    private val crosshair=android.graphics.Paint(3).apply{color=Color.argb(210,255,194,77);strokeWidth=1.4f;pathEffect=android.graphics.DashPathEffect(floatArrayOf(5f,5f),0f)}
    private val up=Color.rgb(45,210,154); private val down=Color.rgb(246,103,126)
    private val scaleDetector=android.view.ScaleGestureDetector(context,object:android.view.ScaleGestureDetector.SimpleOnScaleGestureListener(){
        override fun onScale(detector:android.view.ScaleGestureDetector):Boolean{
            visibleBars=(visibleBars/detector.scaleFactor).toInt().coerceIn(12,100)
            scrollBack=scrollBack.coerceIn(0,(bars.size-visibleBars).coerceAtLeast(0))
            invalidate();return true
        }
    })
    private val gestureDetector=android.view.GestureDetector(context,object:android.view.GestureDetector.SimpleOnGestureListener(){
        override fun onScroll(e1:android.view.MotionEvent?,e2:android.view.MotionEvent,dx:Float,dy:Float):Boolean{
            val slot=((width-84f)/visibleBars.coerceAtLeast(1)).coerceAtLeast(2f)
            scrollBack=(scrollBack+(dx/slot).toInt()).coerceIn(0,(bars.size-visibleBars).coerceAtLeast(0))
            if(e2.x>=70f&&e2.x<=width-14f){
                val end=(bars.size-scrollBack).coerceIn(1,bars.size)
                val first=(end-visibleBars).coerceAtLeast(0)
                val count=(end-first).coerceAtLeast(1)
                val index=((e2.x-70f)/((width-84f)/count)).toInt().coerceIn(0,count-1)
                crosshairIndex=first+index
            }
            invalidate();return true
        }
        override fun onSingleTapUp(e:android.view.MotionEvent):Boolean{
            val end=(bars.size-scrollBack).coerceIn(1,bars.size)
            val first=(end-visibleBars).coerceAtLeast(0)
            val count=(end-first).coerceAtLeast(1)
            val index=((e.x-70f)/((width-84f)/count)).toInt().coerceIn(0,count-1)
            crosshairIndex=first+index;invalidate();performClick();return true
        }
    })
    fun setBars(items:List<CandleBar>){
        bars.clear();bars.addAll(items.filter{it.open.isFinite()&&it.high.isFinite()&&it.low.isFinite()&&it.close.isFinite()&&it.high>=it.low}.takeLast(300))
        scrollBack=scrollBack.coerceIn(0,(bars.size-visibleBars).coerceAtLeast(0))
        if(crosshairIndex !in bars.indices)crosshairIndex=-1
        animate().cancel();alpha=0.72f;animate().alpha(1f).setDuration(360).start();invalidate()
    }
    private fun emaSeries(period:Int):DoubleArray{
        val values=DoubleArray(bars.size){Double.NaN}
        if(bars.size<period)return values
        val k=2.0/(period+1.0)
        var ema=(0 until period).map{bars[it].close}.average()
        values[period-1]=ema
        for(i in period until bars.size){ema=bars[i].close*k+ema*(1.0-k);values[i]=ema}
        return values
    }
    private fun bollingerSeries(period:Int,multiplier:Double,upper:Boolean):DoubleArray{
        val values=DoubleArray(bars.size){Double.NaN}
        if(bars.size<period)return values
        for(i in period-1 until bars.size){
            val sample=(i-period+1..i).map{bars[it].close}
            val mean=sample.average()
            val variance=sample.sumOf{(it-mean)*(it-mean)}/sample.size
            val width=kotlin.math.sqrt(variance)*multiplier
            values[i]=mean+(if(upper)width else -width)
        }
        return values
    }
    override fun onTouchEvent(event:android.view.MotionEvent):Boolean{
        scaleDetector.onTouchEvent(event);gestureDetector.onTouchEvent(event)
        if(event.actionMasked==android.view.MotionEvent.ACTION_UP){performClick()}
        return true
    }
    override fun performClick():Boolean{super.performClick();return true}
    override fun onDraw(canvas:android.graphics.Canvas){
        super.onDraw(canvas);canvas.drawColor(Color.rgb(12,25,42))
        val l=70f;val r=width-14f;val t=18f;val b=height-55f
        if(bars.isEmpty()){canvas.drawText("Menunggu OHLC live dari MT5…",l,t+70,text);return}
        val end=(bars.size-scrollBack).coerceIn(1,bars.size)
        val first=(end-visibleBars).coerceAtLeast(0)
        val shown=bars.subList(first,end)
        val ema20=emaSeries(20);val ema50=emaSeries(50)
        val bbUpper=bollingerSeries(20,2.0,true);val bbLower=bollingerSeries(20,2.0,false)
        val overlayValues=(first until end).flatMap{idx->listOf(ema20[idx],ema50[idx],bbUpper[idx],bbLower[idx])}.filter{it.isFinite()}
        val low=minOf(shown.minOf{it.low},overlayValues.minOrNull()?:shown.minOf{it.low})
        val high=maxOf(shown.maxOf{it.high},overlayValues.maxOrNull()?:shown.maxOf{it.high})
        val range=(high-low).coerceAtLeast(0.00001)
        fun y(v:Double)=b-((v-low)/range).toFloat()*(b-t)
        for(i in 0..4){val yy=t+(b-t)*i/4f;canvas.drawLine(l,yy,r,yy,grid);val v=high-(range*i/4.0);canvas.drawText(String.format(java.util.Locale.US,"%.2f",v),4f,yy+7f,text)}
        val slot=(r-l)/shown.size.coerceAtLeast(1);val cw=(slot*0.58f).coerceAtLeast(3f)
        shown.forEachIndexed{i,c->
            val x=l+slot*(i+0.5f);val color=if(c.close>=c.open)up else down;wick.color=color;body.color=color
            canvas.drawLine(x,y(c.high),x,y(c.low),wick)
            val top=minOf(y(c.open),y(c.close));val bottom=maxOf(y(c.open),y(c.close))
            canvas.drawRect(x-cw/2,top,x+cw/2,maxOf(top+3f,bottom),body)
        }
        fun drawOverlay(values:DoubleArray,paint:android.graphics.Paint){
            val path=android.graphics.Path();var started=false
            for(idx in first until end){
                val value=values[idx]
                if(value.isFinite()){
                    val x=l+slot*(idx-first+0.5f);val yy=y(value)
                    if(!started){path.moveTo(x,yy);started=true}else path.lineTo(x,yy)
                }else started=false
            }
            canvas.drawPath(path,paint)
        }
        drawOverlay(bbUpper,bollingerPaint);drawOverlay(bbLower,bollingerPaint)
        drawOverlay(ema50,ema50Paint);drawOverlay(ema20,ema20Paint)
        canvas.drawText("EMA20 • EMA50 • BB20",r-220f,t+16f,timeText)
        val last=shown.last();val lastY=y(last.close)
        canvas.drawLine(l,lastY,r,lastY,priceLine)
        canvas.drawText(String.format(java.util.Locale.US,"%.2f",last.close),l+5f,(lastY-7f).coerceAtLeast(t+18f),text)
        if(crosshairIndex in first until end){
            val idx=crosshairIndex-first;val c=bars[crosshairIndex];val x=l+slot*(idx+0.5f)
            canvas.drawLine(x,t,x,b,crosshair)
            val info="O ${c.open}  H ${c.high}  L ${c.low}  C ${c.close}"
            canvas.drawText(info,l,t+16f,timeText)
        }
        val fmt=java.text.SimpleDateFormat("HH:mm",java.util.Locale.getDefault())
        val firstTime=fmt.format(java.util.Date(shown.first().time*1000))
        val midTime=fmt.format(java.util.Date(shown[shown.size/2].time*1000))
        val lastTime=fmt.format(java.util.Date(last.time*1000))
        canvas.drawText(firstTime,l,b+23f,timeText)
        canvas.drawText(midTime,(l+r)/2f-20f,b+23f,timeText)
        val lastWidth=timeText.measureText(lastTime)
        canvas.drawText(lastTime,r-lastWidth,b+23f,timeText)
        canvas.drawText("LIVE • ${shown.size} candles • pinch zoom / geser",l,b+45f,timeText)
    }
}
private class PerformanceChartView(context:android.content.Context):View(context){
    private var values:List<Double> = emptyList()
    private val grid=android.graphics.Paint(3).apply{color=Color.argb(42,150,175,205);strokeWidth=1f}
    private val line=android.graphics.Paint(3).apply{color=Color.rgb(45,210,154);strokeWidth=3f;style=android.graphics.Paint.Style.STROKE;strokeCap=android.graphics.Paint.Cap.ROUND;strokeJoin=android.graphics.Paint.Join.ROUND}
    private val zero=android.graphics.Paint(3).apply{color=Color.argb(170,255,194,77);strokeWidth=1.5f;pathEffect=android.graphics.DashPathEffect(floatArrayOf(7f,6f),0f)}
    private val text=android.graphics.Paint(3).apply{color=Color.rgb(165,184,207);textSize=18f}
    fun setCurve(items:List<Double>){values=items.filter{it.isFinite()};invalidate()}
    override fun onDraw(canvas:android.graphics.Canvas){
        super.onDraw(canvas);canvas.drawColor(Color.rgb(12,25,42))
        val l=18f;val r=width-18f;val t=22f;val b=height-24f
        if(values.isEmpty()){canvas.drawText("Belum ada transaksi tertutup untuk kurva equity.",l,t+35f,text);return}
        val low=minOf(0.0,values.minOrNull()?:0.0);val high=maxOf(0.0,values.maxOrNull()?:0.0);val range=(high-low).coerceAtLeast(0.01)
        fun y(v:Double)=b-((v-low)/range).toFloat()*(b-t)
        for(i in 0..3){val yy=t+(b-t)*i/3f;canvas.drawLine(l,yy,r,yy,grid);val v=high-range*i/3.0;canvas.drawText(String.format(java.util.Locale.US,"%.2f",v),l,yy-3f,text)}
        canvas.drawLine(l,y(0.0),r,y(0.0),zero)
        val path=android.graphics.Path();val dx=(r-l)/(values.size-1).coerceAtLeast(1)
        values.forEachIndexed{i,v->val x=l+i*dx;if(i==0)path.moveTo(x,y(v))else path.lineTo(x,y(v))}
        canvas.drawPath(path,line)
        canvas.drawText("Cumulative net P/L • ${values.size} closed deals",l,b+18f,text)
    }
}
class MainActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private val aiIo = Executors.newSingleThreadExecutor()
    private val commandIo = Executors.newSingleThreadExecutor()
    private lateinit var localDb: LocalTradeDatabase
    private lateinit var root: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var dataText: TextView
    private lateinit var riskText: TextView
    private lateinit var riskInput: EditText
    private lateinit var maxRiskInput: EditText
    private lateinit var maxPosInput: EditText
    private lateinit var logText: TextView
    private lateinit var marketText: TextView
    private lateinit var analysisText: TextView
    private lateinit var eaSwitch: Switch
    private lateinit var masterSwitch: Switch
    private lateinit var candleChart: CandleChartView
    private lateinit var candleInfo: TextView
    private lateinit var aiText: TextView
    private lateinit var performanceText: TextView
    private lateinit var performanceChart: PerformanceChartView
    private lateinit var intelligenceText: TextView
    private lateinit var trafficText: TextView
    private lateinit var positionsTable: LinearLayout
    private lateinit var pendingTable: LinearLayout
    private var selectedTimeframe = "M15"
    private val timeframeButtons = mutableMapOf<String,TextView>()
    private val apiRequestCount = java.util.concurrent.atomic.AtomicInteger(0)
    @Volatile private var lastAiLatencyMs = 0L
    private var lastApiLatencyMs = 0L
    private var lastAiRequestAt = 0L
    private var aiRequestInFlight = false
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
        localDb = LocalTradeDatabase(this); buildUi(); setContentView(root); scheduleBackgroundMonitor(); restoreCachedAi(); restoreCachedHistory(); refresh()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 40)
        root.postDelayed(object : Runnable {
            override fun run() { if (!isFinishing) { refresh(); root.postDelayed(this, 10000) } }
        }, 10000)
    }
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==704&&resultCode==RESULT_OK){
            val code=data?.getStringExtra("pair_code").orEmpty()
            if(code.isNotBlank()){codeInput.setText(code);codeInput.setSelection(code.length);Toast.makeText(this,"Kode QR terbaca. Lanjutkan pairing aman.",Toast.LENGTH_SHORT).show()}
        }
    }

    private fun buildUi() {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20, 22, 20, 12) }
        val brandRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
        val logo = PremiumLogoView(this).apply {
            contentDescription = "Logo Mitra Abadi Trader"
            elevation = 12f
        }
        brandRow.addView(logo, LinearLayout.LayoutParams(58,58).apply { rightMargin = 14 })
        val brandTitles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brandTitles.addView(label("Easy GOLD MT5",23,amber,true))
        brandTitles.addView(label("AUTO TRADING EXPERT ADVISOR",10,white,true))
        brandTitles.addView(label("XAUUSDc • EXNESS • VPS CONNECTED",9,muted,true))
        brandRow.addView(brandTitles, LinearLayout.LayoutParams(0,-2,1f))
        header.addView(brandRow)
        ObjectAnimator.ofFloat(logo, View.ROTATION, -3f, 3f, -3f).apply { duration = 5200; repeatCount = ObjectAnimator.INFINITE; interpolator = AccelerateDecelerateInterpolator(); start() }
        ObjectAnimator.ofFloat(logo, View.SCALE_X, 0.96f, 1.04f, 0.96f).apply { duration = 3100; repeatCount = ObjectAnimator.INFINITE; interpolator = AccelerateDecelerateInterpolator(); start() }
        ObjectAnimator.ofFloat(logo, View.SCALE_Y, 0.96f, 1.04f, 0.96f).apply { duration = 3100; repeatCount = ObjectAnimator.INFINITE; interpolator = AccelerateDecelerateInterpolator(); start() }
        header.addView(PremiumPulseBanner(this), LinearLayout.LayoutParams(-1,(72*resources.displayMetrics.density).toInt()).apply { topMargin = (12*resources.displayMetrics.density).toInt() })
        header.addView(label("TRADING OTOMATIS • DATA LIVE DARI VPS/MT5",11,blue,true))
        statusText = label("● OFFLINE / DATA BELUM TERSEDIA",12,red,true); header.addView(statusText); root.addView(header)
        val scroll = ScrollView(this); val body = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(12,4,12,30) }
        scroll.addView(body); root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        body.addView(section("KONTROL ROBOT • AUTO / MASTER GATE"))
        eaSwitch = addToggle(body,"EA MASTER • AUTO ENTRY","ea_enabled",green)
        masterSwitch = addToggle(body,"MASTER TRADING GATE","master_gate_enabled",amber)
        addButton(body,"EMERGENCY STOP • HENTIKAN ENTRY BARU",red) { emergencyStop() }
        val overviewAnchor=section("RINGKASAN AKUN • LIVE MT5")
        body.addView(overviewAnchor)
        dataText = label("Saldo       —\nEquity      —\nProfit/Loss —\nFree Margin —\nMargin      —\nMargin Level—\n\nBelum ada data live. Pasangkan aplikasi dengan VPS.",15,white,false)
        card(body,dataText)
        val marketAnchor=section("HARGA LIVE XAUUSDc")
        body.addView(marketAnchor)
        marketText = label("Menunggu harga bid/ask dari MT5…",13,white,false)
        card(body,marketText)
        body.addView(section("CANDLESTICK LIVE • MULTI TIMEFRAME"))
        val tfScroll=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false}
        val tfRow=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        listOf("M1","M5","M15","M30","H1","H4","D1","W1","MN1").forEach{tf->
            val chip=TextView(this).apply{text=tf;textSize=12f;gravity=android.view.Gravity.CENTER;setPadding(15,12,15,12);setTextColor(white);background=GradientDrawable().apply{cornerRadius=22f;setColor(if(tf==selectedTimeframe)blue else panel)};setOnClickListener{selectedTimeframe=tf;updateTimeframeButtons();refreshCandleChart()}}
            timeframeButtons[tf]=chip;tfRow.addView(chip,LinearLayout.LayoutParams(-2,-2).apply{rightMargin=6})
        }
        tfScroll.addView(tfRow);body.addView(tfScroll,marginParams())
        candleChart=CandleChartView(this).apply{layoutParams=LinearLayout.LayoutParams(-1,(250*resources.displayMetrics.density).toInt())}
        card(body,candleChart)
        candleInfo=label("Menunggu OHLC dari MT5…",11,muted,false);card(body,candleInfo)
        body.addView(section("ANALISIS & ALASAN ROBOT MENUNGGU"))
        analysisText = label("Menunggu analisis live…",13,white,false)
        card(body,analysisText)
        body.addView(section("LOCAL MULTI-TIMEFRAME INTELLIGENCE"))
        intelligenceText = label("Menunggu candle yang cukup untuk menghitung indikator…",13,white,false)
        card(body,intelligenceText)
        body.addView(section("MULTI-AI • AUTO FAILOVER"))
        aiText=label("AI menunggu data candlestick live. VPS membuat keputusan AI sekitar setiap 60 detik; aplikasi menampilkan hasil terbaru saat diminta. Sinyal EA tetap wajib lolos seluruh proteksi.",13,white,false)
        card(body,aiText)
        addButton(body,"JALANKAN ANALISIS MULTI-AI",amber){loadAiAnalysis()}
        body.addView(section("TRAFIK API & LATENSI REAL"))
        trafficText=label("Mengukur koneksi API dari aplikasi…",12,white,false);card(body,trafficText)
        body.addView(section("SISTEM & KONTROL"))
        addButton(body,"REFRESH DATA SEKARANG",blue) { refresh() }
        val tradeAnchor=section("POSISI AKTIF & PENDING ORDER")
        body.addView(tradeAnchor)
        positionsTable=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        card(body,positionsTable)
        body.addView(section("TABEL PENDING ORDER"))
        pendingTable=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        card(body,pendingTable)
        addButton(body,"POSISI & PENDING ORDER",blue) { showPositions() }
        addButton(body,"ORDER BUY / SELL XAUUSDc",green) { showOrderDialog() }
        addButton(body,"KELOLA TIKET: CLOSE / MODIFY / CANCEL",amber) { showManageDialog() }
        val chartAnchor=section("CHART & ANALISIS PERFORMA")
        body.addView(chartAnchor)
        performanceText=label("Menunggu riwayat transaksi tertutup dari MT5…",13,white,false);card(body,performanceText)
        performanceChart=PerformanceChartView(this);card(body,performanceChart)
        addButton(body,"RIWAYAT TRANSAKSI",blue) { loadHistory() }
        addButton(body,"EKSPOR RIWAYAT KE CSV",green) { exportHistoryCsv() }
        addButton(body,"ANALISIS PERFORMA PREMIUM",amber) { startActivity(Intent(this,AdvancedAnalyticsActivity::class.java)) }
        addButton(body,"LOG AKTIVITAS KONTROL",blue) { loadAudit() }
        val toolsAnchor=section("TOOLS & UTILITAS")
        body.addView(toolsAnchor)
        val toolsGrid=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        fun addToolRow(leftTitle:String,leftSub:String,leftAction:()->Unit,rightTitle:String,rightSub:String,rightAction:()->Unit){
            val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
            row.addView(toolCard(leftTitle,leftSub,leftAction),LinearLayout.LayoutParams(0,-2,1f).apply{rightMargin=5})
            row.addView(toolCard(rightTitle,rightSub,rightAction),LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=5})
            toolsGrid.addView(row,marginParams())
        }
        addToolRow("Analisis & Laporan","Statistik, equity curve, laporan premium",{startActivity(Intent(this,AdvancedAnalyticsActivity::class.java))},"Riwayat Trading","Transaksi tertutup dan histori MT5",{loadHistory()})
        addToolRow("Ekspor Laporan","Unduh riwayat dalam CSV",{exportHistoryCsv()},"Jurnal Aktivitas","Audit kontrol EA dan sistem",{loadAudit()})
        addToolRow("Koneksi VPS & MT5","Pairing QR dan uji koneksi",{scroll.post{scroll.smoothScrollTo(0,urlInput.top)}},"Pengaturan Risiko","Risk, batas total, maksimum posisi",{scroll.post{scroll.smoothScrollTo(0,riskInput.top)}})
        addToolRow("Robot Melayang","Aktifkan panel floating",{enableOverlay()},"Mode Picture-in-Picture","Pantau status di jendela kecil",{enterPip()})
        card(body,toolsGrid)
        val settingsAnchor=section("PENGATURAN LANJUTAN • PARAMETER RISIKO VPS")
        body.addView(settingsAnchor)
        riskText=label("Memuat parameter risiko...",13,white,false);card(body,riskText)
        riskInput=numericField("Risk per transaksi (%)","0.25")
        maxRiskInput=numericField("Batas total risiko (%)","1.0")
        maxPosInput=numericField("Maksimum posisi (1–5)","5",false)
        body.addView(riskInput,marginParams());body.addView(maxRiskInput,marginParams())
        body.addView(maxPosInput,marginParams())
        addButton(body,"SIMPAN PARAMETER RISIKO",amber) { saveRiskSettings() }
        addButton(body,"AKTIFKAN ROBOT MELAYANG",green) { enableOverlay() }
        addButton(body,"GAMBAR-DALAM-GAMBAR",amber) { enterPip() }
        body.addView(section("PAIRING VPS"))
        val cfg=SecretStore.loadConfig(this)
        urlInput=EditText(this).apply { setText(cfg?.baseUrl ?: ApiClient.defaultUrl()); hint="https://alamat-api"; setHintTextColor(muted); setTextColor(white); setSingleLine(true); setPadding(14,12,14,12); setBackgroundColor(panel) }
        codeInput=EditText(this).apply { hint="Kode pairing awal (bukan password MT5)"; setHintTextColor(muted); setTextColor(white); setSingleLine(true); inputType=129; setPadding(14,12,14,12); setBackgroundColor(panel) }
        body.addView(urlInput,marginParams()); body.addView(codeInput,marginParams())
        addButton(body,"SCAN QR PAIRING",green) { startActivityForResult(Intent(this,QrPairActivity::class.java),704) }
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
        val items=listOf("⌂\nHOME" to overviewAnchor,"▥\nCHART" to chartAnchor,"⇄\nTRADING" to tradeAnchor,"⚒\nTOOLS" to toolsAnchor,"⋯\nMORE" to settingsAnchor)
        for((name,target) in items){
            val item=TextView(this).apply { text=name; textSize=10f; gravity=android.view.Gravity.CENTER; setTextColor(Color.rgb(190,213,235)); typeface=android.graphics.Typeface.DEFAULT_BOLD; setPadding(4,12,4,12); setOnClickListener{scroll.post{scroll.smoothScrollTo(0,target.top)}} }
            nav.addView(item,LinearLayout.LayoutParams(0,-2,1f))
        }
        root.addView(nav,LinearLayout.LayoutParams(-1,-2))
    }

    private fun toolCard(title:String,subtitle:String,action:()->Unit):View{
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=android.view.Gravity.CENTER_VERTICAL;minimumHeight=(82*resources.displayMetrics.density).toInt();setPadding(13,12,13,12);background=GradientDrawable().apply{setColor(Color.rgb(13,30,53));cornerRadius=18f;setStroke(1,Color.argb(130,54,126,225))};isClickable=true;isFocusable=true;elevation=3f}
        box.addView(label(title,13,white,true));box.addView(label(subtitle,10,muted,false));box.setOnClickListener{action()};return box
    }

    private fun scheduleBackgroundMonitor() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<TradingHealthWorker>(15, java.util.concurrent.TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(applicationContext).enqueueUniquePeriodicWork(
            TradingHealthWorker.UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun refresh() {
        if(SecretStore.loadConfig(this)==null){statusText.text="● OFFLINE • BELUM DIPASANGKAN";statusText.setTextColor(red);return}
        io.execute { try {
            val started=android.os.SystemClock.elapsedRealtime()
            val s=ApiClient.request(this,"/v1/status"); val a=ApiClient.request(this,"/v1/account")
            lastApiLatencyMs=android.os.SystemClock.elapsedRealtime()-started
            apiRequestCount.addAndGet(2)
            currentStatus=s; currentAccount=a
            runOnUiThread {
                val online=s.optBoolean("connected")&&!s.optBoolean("stale")
                val dailyLocked=s.optBoolean("dailyLossLocked")
                statusText.text=when {
                    !online -> "● OFFLINE / DATA KEDALUWARSA"
                    dailyLocked -> "● PROTEKSI DAILY LOSS AKTIF • ENTRY TERKUNCI"
                    else -> "● TERHUBUNG • DATA LIVE"
                }
                statusText.setTextColor(if(!online) red else if(dailyLocked) amber else green)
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
                    val bid=market.optDouble("bid",0.0)
                    val ask=market.optDouble("ask",0.0)
                    val aiSpread=s.optJSONObject("aiSpread")
                    val aiDecision=aiSpread?.optString("decision","HOLD") ?: "HOLD"
                    val aiReason=aiSpread?.optString("reason","AI spread verdict unavailable") ?: "AI spread verdict unavailable"
                    val aiFresh=aiSpread?.optBoolean("fresh",false) ?: false
                    marketText.text="BID   "+bid+"\nASK   "+ask+
                        "\nSPREAD   "+spread+" points\nAI SPREAD   "+(if(aiFresh)aiDecision else "HOLD / STALE")+
                        "\nAI REASON   "+aiReason+
                        "\nUsia quote   "+market.optString("tickAgeSeconds","—")+" detik"
                    candleInfo.text="Timeframe "+selectedTimeframe+" • AI spread "+aiDecision+" • ATR M15 "+market.optDouble("atrM15Points",0.0)+" pts"
                    refreshCandleChart()
                    analysisText.text=if(dailyLocked){
                        "ENTRY DITAHAN • DAILY LOSS GUARD AKTIF\nBatas kerugian harian telah tercapai. EA harus menahan entry baru; posisi yang masih terbuka tetap dikelola sesuai SL/TP."
                    } else if(!aiFresh || aiDecision!="ALLOW"){
                        "ENTRY DITAHAN • AI SPREAD HOLD\n"+aiReason
                    } else when(market.optString("entryBlockReason","UNKNOWN")){
                        "ALGO_TRADING_DISABLED" -> "ENTRY DITAHAN • ALGO TRADING MT5 OFF\nIzin trading otomatis terminal belum aktif."
                        "MT5_DISCONNECTED" -> "ENTRY DITAHAN • MT5 TERPUTUS\nMenunggu koneksi terminal pulih."
                        "NO_FRESH_QUOTE" -> "ENTRY DITAHAN • QUOTE TIDAK FRESH\nMenunggu tick harga terbaru."
                        else -> "AI SPREAD ALLOW • MENUNGGU SINYAL ARAH\nAI menilai biaya spread layak, tetapi entry tetap menunggu sinyal arah, konfirmasi timeframe, margin, dan seluruh batas risiko."
                    }
                } else {
                    marketText.text="Data bid/ask belum tersedia."
                    analysisText.text="Belum menerima analisis pasar dari VPS."
                }
                updatePositionsTable(a)
                updatePendingTable(a)
                trafficText.text="Request API terukur: ${apiRequestCount.get()} • Latensi terakhir: ${lastApiLatencyMs} ms\nHeartbeat VPS: ${s.optString("updatedAt","—")}\nQuote age: ${a.optJSONObject("market")?.optString("tickAgeSeconds","—")} detik"
                if(System.currentTimeMillis()-lastAiRequestAt>=300000L){loadAiAnalysis()}
                val risk=s.optJSONObject("risk")
                val aiRisk=s.optJSONObject("aiSpread")
                val aiDailyStop=aiRisk?.optDouble("dailyStopPct",5.0) ?: 5.0
                val aiDailyReason=aiRisk?.optString("dailyStopReason","AI tidak tersedia; fallback konservatif 5%") ?: "AI tidak tersedia; fallback konservatif 5%"
                val aiRiskFresh=aiRisk?.optBoolean("fresh",false) ?: false
                riskText.text=if(risk!=null) "Live orders: " + (if(risk.optBoolean("enableLiveOrders"))"ON" else "OFF") +
                    "\nRisk/trade: " + risk.optDouble("riskPct",0.0) + "%" +
                    "\nBatas total risiko: " + risk.optDouble("maxRiskPct",0.0) + "%" +
                    "\nAI DAILY STOP: " + aiDailyStop + "% • " + (if(aiRiskFresh)"LIVE" else "FALLBACK") +
                    "\nAlasan AI: " + aiDailyReason +
                    "\nBatas keras harian: " + 15.0 + "% (batas keras; AI mengatur batas aktif)" +
                    "\nMaks. posisi: " + risk.optInt("maxPositions",0) +
                    "\nSpread: AI menilai biaya transaksi, ATR, volatilitas, dan peluang bersih tanpa batas angka manual."
                    else "Parameter risiko belum tersedia dari VPS."
                if(risk!=null){
                    if(!riskInput.hasFocus())riskInput.setText(risk.opt("riskPct").toString())
                    if(!maxRiskInput.hasFocus())maxRiskInput.setText(risk.opt("maxRiskPct").toString())
                    if(!maxPosInput.hasFocus())maxPosInput.setText(risk.opt("maxPositions").toString())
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
        holder.addView(label(if(name=="ea_enabled")"ON mengaktifkan EA dan Master Gate sekaligus; robot entry hanya saat sinyal dan seluruh proteksi lolos." else "Gerbang pengaman tambahan. OFF menahan seluruh entry baru meskipun EA ON.",10,muted,false))
        parent.addView(holder,marginParams())
        return sw
    }
    private fun numericField(hintText:String,defaultText:String,decimal:Boolean=true)=EditText(this).apply{
        hint=hintText;setHintTextColor(muted);setTextColor(white);setSingleLine(true);setText(defaultText)
        inputType=android.text.InputType.TYPE_CLASS_NUMBER or (if(decimal) android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL else 0)
        setPadding(14,12,14,12);setBackgroundColor(panel)
    }
    private fun emergencyStop(){
        if(!currentStatus.optBoolean("controlsReady",false)){
            alert("Emergency Stop belum terhubung","Bridge belum mengonfirmasi kontrol EA. Periksa koneksi VPS/MT5. Tidak ada perubahan yang diasumsikan.");return
        }
        AlertDialog.Builder(this).setTitle("EMERGENCY STOP")
            .setMessage("Hentikan pembukaan posisi baru dengan mematikan EA dan Master Gate? Posisi terbuka dan Stop Loss/Take Profit tidak akan dihapus atau ditutup oleh tindakan ini.")
            .setNegativeButton("BATAL",null).setPositiveButton("HENTIKAN ENTRY"){
                _,_-> commandIo.execute{
                    try{
                        ApiClient.request(this,"/v1/control","POST",JSONObject().put("name","ea_enabled").put("enabled",false).put("confirm",true))
                        ApiClient.request(this,"/v1/control","POST",JSONObject().put("name","master_gate_enabled").put("enabled",false).put("confirm",true))
                        runOnUiThread{Toast.makeText(this,"Emergency Stop dikirim; memverifikasi status VPS…",Toast.LENGTH_LONG).show();refresh()}
                    }catch(e:Exception){runOnUiThread{alert("Emergency Stop gagal",e.message?:"VPS tidak tersedia. Verifikasi status MT5 secara langsung.")}}
                }
            }.show()
    }

    private fun saveRiskSettings(){
        try{
            val r=riskInput.text.toString().toDouble()
            val m=maxRiskInput.text.toString().toDouble()
            val d=15.0 // fixed hard ceiling; active daily stop is AI-managed
            val n=maxPosInput.text.toString().toInt()
            val invalid=RiskPolicy.validate(r,m,d,n)
            if(invalid!=null){alert("Nilai di luar batas aman",invalid);return}
            AlertDialog.Builder(this).setTitle("Konfirmasi perubahan risiko")
                .setMessage("Terapkan Risk "+r+"%, batas total "+m+"%, batas keras harian "+d+"% (maksimal 15%), maksimum "+n+" posisi. Batas harian aktif dipilih AI secara otomatis dan hanya boleh diperketat, tidak boleh dilonggarkan selama hari berjalan.")
                .setNegativeButton("Batal",null).setPositiveButton("Terapkan"){_,_->io.execute{try{
                    val body=JSONObject().put("riskPct",r).put("maxRiskPct",m).put("dailyStopPct",d).put("maxPositions",n).put("confirm",true)
                    ApiClient.request(this,"/v1/settings","POST",body)
                    runOnUiThread{Toast.makeText(this,"Pengaturan diterima; menunggu sinkronisasi VPS",Toast.LENGTH_LONG).show();refresh()}
                }catch(e:Exception){runOnUiThread{alert("Gagal menyimpan",e.message?:"API tidak tersedia")}}}}.show()
        }catch(e:Exception){alert("Periksa input","Semua parameter harus berupa angka yang valid.")}
    }
    private fun fmt(o:JSONObject,k:String)=if(o.has(k)&&!o.isNull(k)) o.opt(k).toString() else "—"
    private fun confirmControl(name:String,enabled:Boolean){
        if(!currentStatus.optBoolean("controlsReady",false)){alert("Kontrol belum aktif","EA belum mengonfirmasi integrasi kontrol. Tidak ada perubahan trading yang dikirim.");return}
        val target=!enabled
        val previousMaster=currentStatus.optBoolean("masterGateEnabled")
        io.execute{try{
            if(name=="ea_enabled"){
                if(target){
                    ApiClient.request(this,"/v1/control","POST",JSONObject().put("name","master_gate_enabled").put("enabled",true).put("confirm",true))
                    ApiClient.request(this,"/v1/control","POST",JSONObject().put("name","ea_enabled").put("enabled",true).put("confirm",true))
                }else{
                    ApiClient.request(this,"/v1/control","POST",JSONObject().put("name","ea_enabled").put("enabled",false).put("confirm",true))
                    ApiClient.request(this,"/v1/control","POST",JSONObject().put("name","master_gate_enabled").put("enabled",false).put("confirm",true))
                }
            }else{
                ApiClient.request(this,"/v1/control","POST",JSONObject().put("name",name).put("enabled",target).put("confirm",true))
            }
            runOnUiThread{Toast.makeText(this,if(target)"Robot dan gerbang trading diaktifkan. Menunggu sinyal valid." else "EA dan gerbang trading dimatikan; entry baru berhenti.",Toast.LENGTH_SHORT).show();refresh()}
        }catch(e:Exception){runOnUiThread{
            syncingSwitches=true
            if(name=="ea_enabled"){eaSwitch.isChecked=enabled;masterSwitch.isChecked=previousMaster}else masterSwitch.isChecked=enabled
            syncingSwitches=false
            alert("Kontrol gagal",e.message?:"API tidak tersedia; status sakelar dikembalikan.")
        }}}
    }
    private fun showOrderDialog(){
        if(!currentStatus.optBoolean("connected",false)||currentStatus.optBoolean("stale",true)){alert("ORDER DITAHAN","Data MT5 belum live atau koneksi tidak sehat. Tunggu data akun dan harga terbaru.");return}
        if(currentStatus.optBoolean("dailyLossLocked",false)){alert("DAILY STOP AKTIF","Batas rugi harian sudah tercapai. Order manual ditolak.");return}
        val market=currentStatus.optJSONObject("market")?:JSONObject()
        val openCount=currentAccount.optJSONArray("positions")?.length()?:0
        if(!RiskPolicy.canOpenMore(openCount,5)){alert("BATAS POSISI TERCAPAI","Maksimum 5 posisi aktif. Tutup posisi sebelum membuka yang baru.");return}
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
        commandIo.execute{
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

    private fun updateTimeframeButtons(){
        timeframeButtons.forEach{(tf,v)->v.background=GradientDrawable().apply{cornerRadius=22f;setColor(if(tf==selectedTimeframe)blue else panel)};v.setTextColor(white)}
    }
    private fun refreshCandleChart(){
        val market=currentAccount.optJSONObject("market")
        val all=market?.optJSONObject("candles")
        val arr=all?.optJSONArray(selectedTimeframe)
        val bars=mutableListOf<CandleBar>()
        if(arr!=null)for(i in 0 until arr.length()){
            val x=arr.optJSONObject(i)?:continue
            val o=x.optDouble("open",Double.NaN);val h=x.optDouble("high",Double.NaN)
            val l=x.optDouble("low",Double.NaN);val c=x.optDouble("close",Double.NaN)
            if(o.isFinite()&&h.isFinite()&&l.isFinite()&&c.isFinite()&&h>=l)bars.add(CandleBar(x.optLong("time"),o,h,l,c))
        }
        candleChart.setBars(bars)
        updateLocalIntelligence()
        val last=bars.lastOrNull()
        candleInfo.text=if(last==null)"$selectedTimeframe • Data OHLC belum tersedia dari bridge." else
            "$selectedTimeframe • ${bars.size} candle • O ${last.open}  H ${last.high}  L ${last.low}  C ${last.close}"
    }
    private fun updateLocalIntelligence(){
        val all=currentAccount.optJSONObject("market")?.optJSONObject("candles")
        if(all==null){intelligenceText.text="Data multi-timeframe belum tersedia dari VPS.";return}
        val timeframes=listOf("M1","M5","M15","M30","H1","H4","D1","W1","MN1")
        val reports=mutableListOf<MarketIntelligence.Report>()
        for(tf in timeframes){
            val arr=all.optJSONArray(tf)?:continue
            val candles=mutableListOf<MarketIntelligence.Candle>()
            for(i in 0 until arr.length()){
                val c=arr.optJSONObject(i)?:continue
                val o=c.optDouble("open",Double.NaN);val h=c.optDouble("high",Double.NaN)
                val l=c.optDouble("low",Double.NaN);val close=c.optDouble("close",Double.NaN)
                if(o.isFinite()&&h.isFinite()&&l.isFinite()&&close.isFinite()&&h>=l)
                    candles.add(MarketIntelligence.Candle(o,h,l,close))
            }
            MarketIntelligence.analyze(tf,candles)?.let{reports.add(it)}
        }
        if(reports.isEmpty()){
            intelligenceText.text="Belum cukup data candle valid. Engine lokal membutuhkan minimal 55 candle per timeframe."
            return
        }
        val aligned=reports.count{it.bias==MarketIntelligence.Bias.BULLISH}
        val bearish=reports.count{it.bias==MarketIntelligence.Bias.BEARISH}
        val neutral=reports.size-aligned-bearish
        val lines=reports.joinToString("\n"){r->
            "${r.timeframe}: ${r.bias.label} • keyakinan indikator ${r.confidence}%\nEMA20/50 ${r.ema20.format2()}/${r.ema50.format2()} • RSI14 ${r.rsi14.format1()} • ATR14 ${r.atr14.format2()}\nMACD ${r.macd.format3()} / signal ${r.macdSignal.format3()} • ADX14 ${r.adx14.format1()} (+DI ${r.plusDi14.format1()} / -DI ${r.minusDi14.format1()})\nBB20 ${r.bollingerLower.format2()} / ${r.bollingerMiddle.format2()} / ${r.bollingerUpper.format2()} • Stoch ${r.stochasticK.format1()}/${r.stochasticD.format1()}\nIchimoku T/K ${r.tenkan.format2()}/${r.kijun.format2()} • Cloud A/B ${r.senkouA.format2()}/${r.senkouB.format2()} • Supertrend ${r.supertrendDirection.label} ${r.supertrend.format2()} • Support ${r.support.format2()} • Resistance ${r.resistance.format2()} • Momentum ${r.momentum.label}"
        }
        val consensus=when{
            aligned>bearish && aligned>=reports.size*0.67 -> "KONFLUENSI NAIK"
            bearish>aligned && bearish>=reports.size*0.67 -> "KONFLUENSI TURUN"
            else -> "CAMPURAN / BELUM KONFLUEN"
        }
        intelligenceText.text="ENGINE LOKAL • $consensus\nTF terukur: ${reports.size}/9 • Naik $aligned • Turun $bearish • Netral $neutral\n\n$lines\n\nIni analisis indikator, bukan prediksi pasti atau instruksi entry. EA tetap wajib meloloskan seluruh filter risiko."
    }
    private fun Double.format2()=String.format(java.util.Locale.US,"%.2f",this)
    private fun Double.format1()=String.format(java.util.Locale.US,"%.1f",this)
    private fun Double.format3()=String.format(java.util.Locale.US,"%.3f",this)
    private fun updatePositionsTable(account:JSONObject){
        positionsTable.removeAllViews()
        val head=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        listOf("TICKET / SIDE","LOT","OPEN","P/L").forEach{head.addView(label(it,10,amber,true),LinearLayout.LayoutParams(0,-2,1f))}
        positionsTable.addView(head)
        val rows=account.optJSONArray("positions")
        if(rows==null||rows.length()==0){positionsTable.addView(label("Belum ada posisi terbuka.",12,muted,false));return}
        for(i in 0 until rows.length()){
            val p=rows.optJSONObject(i)?:continue
            val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;setPadding(0,9,0,9)}
            val side=p.optString("type","—")
            val values=listOf(p.optString("ticket")+"\n"+side,p.optString("volume"),p.optString("openPrice"),p.optString("profit"))
            values.forEachIndexed{idx,value->row.addView(label(value,11,if(idx==3&&p.optDouble("profit")<0)red else white,idx==0),LinearLayout.LayoutParams(0,-2,1f))}
            positionsTable.addView(row)
            val line=View(this).apply{setBackgroundColor(Color.argb(35,150,175,205));layoutParams=LinearLayout.LayoutParams(-1,1)}
            positionsTable.addView(line)
        }
    }
    private fun updatePendingTable(account:JSONObject){
        pendingTable.removeAllViews()
        val head=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        listOf("TICKET / TYPE","VOLUME","PRICE","STATUS").forEach{head.addView(label(it,10,amber,true),LinearLayout.LayoutParams(0,-2,1f))}
        pendingTable.addView(head)
        val rows=account.optJSONArray("orders")
        if(rows==null||rows.length()==0){pendingTable.addView(label("Tidak ada pending order.",12,muted,false));return}
        for(i in 0 until rows.length()){
            val p=rows.optJSONObject(i)?:continue
            val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;setPadding(0,9,0,9)}
            val type=p.optString("type","—")
            listOf(p.optString("ticket")+"\n"+type,p.optString("volume"),p.optString("openPrice"),p.optString("state","ACTIVE")).forEachIndexed{idx,value->
                row.addView(label(value,11,white,idx==0),LinearLayout.LayoutParams(0,-2,1f))
            }
            pendingTable.addView(row)
            pendingTable.addView(View(this).apply{setBackgroundColor(Color.argb(35,150,175,205));layoutParams=LinearLayout.LayoutParams(-1,1)})
        }
    }
    private fun restoreCachedHistory(){
        try{val cached=localDb.loadDeals();if(cached.length()>0)updatePerformance(cached)}
        catch(_:Exception){ /* Keep dashboard live if local history cache is unavailable. */ }
    }
    private fun updatePerformance(deals:org.json.JSONArray){
        val p=PerformanceAnalytics.calculate(deals)
        val locale=java.util.Locale.US
        val winRate=String.format(locale,"%.1f",p.winRate)
        val profitFactor=String.format(locale,"%.2f",p.profitFactor)
        val netProfit=String.format(locale,"%.2f",p.netProfit)
        val drawdown=String.format(locale,"%.2f",p.maxDrawdown)
        val expectancy=String.format(locale,"%.2f",p.expectancy)
        performanceText.text="Trade tertutup: ${p.tradeCount}   •   Menang: ${p.wins}   •   Kalah: ${p.losses}\nWin rate: $winRate%   •   Profit factor: $profitFactor\nNet P/L: $netProfit   •   Max drawdown: $drawdown\nExpectancy/trade: $expectancy"
        performanceChart.setCurve(p.equityCurve)
    }
    private fun restoreCachedAi() {
        try {
            val cached = localDb.latestAi() ?: return
            val provider=cached.optString("provider","AI")
            val model=cached.optString("model","model")
            val generatedAt=cached.optString("generatedAt","—")
            val analysis=cached.optString("analysis","Belum ada ringkasan.")
            aiText.text="TERSIMPAN LOKAL • $provider • $model\nWaktu: $generatedAt\n\n$analysis\n\nData ini adalah hasil terakhir yang tersimpan, bukan analisis live terbaru."
        } catch (_: Exception) { /* Keep the live dashboard usable if local cache is unavailable. */ }
    }
    private fun loadAiAnalysis(){
        if(aiRequestInFlight)return
        aiRequestInFlight=true
        lastAiRequestAt=System.currentTimeMillis()
        aiText.text="Multi-AI sedang menganalisis OHLC live. Urutan failover: Gemini → Groq → OpenRouter → Cloudflare…"
        aiIo.execute{try{
            val aiStarted=android.os.SystemClock.elapsedRealtime()
            val result=ApiClient.request(this,"/v1/ai/analysis?timeframe=$selectedTimeframe","GET",timeoutMs=30000)
            lastAiLatencyMs=android.os.SystemClock.elapsedRealtime()-aiStarted
            apiRequestCount.incrementAndGet()
            val answer=result.optString("analysis","AI tidak mengembalikan analisis.")
            val action=result.optString("action","HOLD").uppercase()
            val confidence=result.optInt("confidence",0)
            val reason=result.optString("reason","Belum ada alasan keputusan.")
            if(!result.optBoolean("available",false))throw IllegalStateException(result.optString("detail",result.optString("error","Analisis AI belum tersedia")))
            localDb.saveAi(result)
            runOnUiThread{
                aiRequestInFlight=false
                aiText.text="MULTI-AI • ${result.optString("provider","AI failover")} • ${result.optString("model","model")}\nKEPUTUSAN VPS: $action • Confidence $confidence%\nAlasan: $reason\nTimeframe fokus: $selectedTimeframe\n\n$answer\n\nData MT5: ${result.optString("dataTime","—")}"
                trafficText.text="Request API terukur: ${apiRequestCount.get()} • Latensi dashboard: ${lastApiLatencyMs} ms • Latensi AI: ${lastAiLatencyMs} ms"
            }
        }catch(e:Exception){runOnUiThread{
            aiRequestInFlight=false
            aiText.text="Semua AI yang terkonfigurasi belum tersedia: ${e.message?: "bridge belum siap"}. Engine indikator lokal dan proteksi EA tetap berjalan."
        }}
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
    private fun loadHistory(){io.execute{try{
        val h=ApiClient.request(this,"/v1/history")
        val deals=h.optJSONArray("deals")?:org.json.JSONArray()
        localDb.saveDeals(deals)
        runOnUiThread{updatePerformance(deals);alert("RIWAYAT 30 HARI • LIVE & TERSIMPAN",deals.toString(2).ifBlank{"Belum ada riwayat."})}
    }catch(e:Exception){
        val cached=try{localDb.loadDeals()}catch(_:Exception){org.json.JSONArray()}
        runOnUiThread{updatePerformance(cached);alert("RIWAYAT • CACHE LOKAL",if(cached.length()>0)"Koneksi bridge gagal (${e.message?: "offline"}). Menampilkan riwayat terakhir yang tersimpan di perangkat.\n\n"+cached.toString(2) else "Bridge offline dan belum ada riwayat tersimpan.")}
    }}}
    private fun exportHistoryCsv(){
        if(Build.VERSION.SDK_INT<29){alert("Ekspor CSV","Ekspor otomatis ke folder Download membutuhkan Android 10 atau lebih baru.");return}
        io.execute{try{
            val response=ApiClient.request(this,"/v1/history")
            val deals=response.optJSONArray("deals")?:org.json.JSONArray()
            localDb.saveDeals(deals)
            val csv=CsvExporter.encode(deals)
            val fileName="Mitra_Abadi_Trade_History_"+java.text.SimpleDateFormat("yyyyMMdd_HHmmss",java.util.Locale.US).format(java.util.Date())+".csv"
            val values=ContentValues().apply{
                put(MediaStore.MediaColumns.DISPLAY_NAME,fileName)
                put(MediaStore.MediaColumns.MIME_TYPE,"text/csv")
                put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/Mitra Abadi Trader")
                put(MediaStore.MediaColumns.IS_PENDING,1)
            }
            val uri=contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values)?:throw IllegalStateException("Android tidak dapat membuat file CSV")
            try{
                contentResolver.openOutputStream(uri)?.use{it.write(csv.toByteArray(Charsets.UTF_8))}?:throw IllegalStateException("File CSV tidak dapat ditulis")
                val done=ContentValues().apply{put(MediaStore.MediaColumns.IS_PENDING,0)}
                contentResolver.update(uri,done,null,null)
            }catch(e:Exception){contentResolver.delete(uri,null,null);throw e}
            runOnUiThread{alert("EKSPOR BERHASIL","${deals.length()} transaksi disimpan ke Download/Mitra Abadi Trader/\\n$fileName")}
        }catch(e:Exception){runOnUiThread{alert("EKSPOR GAGAL",e.message?:"Riwayat tidak tersedia")}}}
    }
    private fun loadAudit(){io.execute{try{val h=ApiClient.request(this,"/v1/audit");runOnUiThread{alert("AUDIT KONTROL",h.optJSONArray("events")?.toString(2)?:"Belum ada aktivitas.")}}catch(e:Exception){runOnUiThread{alert("Audit",e.message?:"Bridge offline")}}}}
    private fun enableOverlay(){
        if(!Settings.canDrawOverlays(this)){startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")));return}
        startForegroundService(Intent(this,FloatingRobotService::class.java));Toast.makeText(this,"Robot melayang aktif",Toast.LENGTH_SHORT).show()
    }
    private fun enterPip(){if(Build.VERSION.SDK_INT>=26)try{enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16,9)).build())}catch(e:Exception){alert("PiP",e.message?:"Tidak didukung")}}
    private fun section(s:String)=label(s,12,amber,true).apply{setPadding(4,18,4,8);letterSpacing=0.08f}
    private fun label(s:String,size:Int,color:Int,bold:Boolean)=TextView(this).apply{text=s;textSize=size.toFloat();setTextColor(color);if(bold)setTypeface(null,android.graphics.Typeface.BOLD);setPadding(2,5,2,5)}
    private fun card(parent:LinearLayout,child:View){val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(16,14,16,14);background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(Color.rgb(25,45,70),panel,Color.rgb(8,19,34))).apply{cornerRadius=20f;setStroke(1,Color.argb(82,190,148,72))};elevation=5f;alpha=0f;translationY=14f};box.addView(child);parent.addView(box,marginParams());box.animate().alpha(1f).translationY(0f).setDuration(420).setStartDelay((parent.childCount*14L).coerceAtMost(300L)).start()}
    private fun addButton(parent:LinearLayout,text:String,color:Int,action:()->Unit){val b=Button(this).apply{this.text=text;setTextColor(Color.rgb(5,15,25));background=GradientDrawable().apply{setColor(color);cornerRadius=18f};isAllCaps=false;textSize=12f;typeface=android.graphics.Typeface.DEFAULT_BOLD;setPadding(12,8,12,8);setOnClickListener{animate().scaleX(0.97f).scaleY(0.97f).setDuration(75).withEndAction{animate().scaleX(1f).scaleY(1f).setDuration(110).start();action()}}};parent.addView(b,marginParams())}
    private fun marginParams()=LinearLayout.LayoutParams(-1,-2).apply{setMargins(0,5,0,5)}
    private fun alert(t:String,m:String){AlertDialog.Builder(this).setTitle(t).setMessage(m).setPositiveButton("Tutup",null).show()}
    override fun onDestroy(){super.onDestroy();io.shutdownNow();aiIo.shutdownNow();commandIo.shutdownNow()}
}
