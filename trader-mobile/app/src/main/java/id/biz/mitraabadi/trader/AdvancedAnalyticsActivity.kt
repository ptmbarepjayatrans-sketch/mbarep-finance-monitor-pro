package id.biz.mitraabadi.trader

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import java.util.Locale
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition

class AdvancedAnalyticsActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        val db=LocalTradeDatabase(this)
        val summary=try{PerformanceAnalytics.calculate(db.loadDeals())}catch(_:Exception){PerformanceAnalytics.calculate(JSONArray())}
        val ai=try{db.latestAi()?.optString("analysis","").orEmpty()}catch(_:Exception){""}
        setContent { TraderAnalyticsScreen(summary,ai){finish()} }
    }
}

private val ink=Color(0xFF07101E)
private val panel=Color(0xFF12243A)
private val gold=Color(0xFFFFC45B)
private val mint=Color(0xFF2DD29A)
private val muted=Color(0xFF9AAFC8)

@Composable
private fun TraderAnalyticsScreen(summary:PerformanceSummary,ai:String,onBack:()->Unit){
    MaterialTheme(colorScheme=darkColorScheme(primary=gold,secondary=mint,background=ink,surface=panel)){
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B1B30),ink)))){
            LazyColumn(contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                item{
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()){
                        val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.trader_orbit))
                        val progress by animateLottieCompositionAsState(composition,iterations=LottieConstants.IterateForever,speed=0.7f)
                        LottieAnimation(composition=composition,progress={progress},modifier=Modifier.size(68.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)){
                            Text("MITRA ABADI • TRADER",fontSize=11.sp,color=gold,fontWeight=FontWeight.Bold)
                            Text("Performance Intelligence",fontSize=26.sp,color=Color.White,fontWeight=FontWeight.ExtraBold)
                            Text("Statistik dari riwayat MT5 yang tersimpan di perangkat",fontSize=12.sp,color=muted)
                        }
                        TextButton(onClick=onBack){Text("KEMBALI",color=gold,fontWeight=FontWeight.Bold)}
                    }
                }
                item{
                    val animated by animateFloatAsState(summary.netProfit.toFloat(),tween(900),label="net-profit")
                    Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(24.dp),modifier=Modifier.fillMaxWidth().animateContentSize()){
                        Column(Modifier.padding(20.dp)){
                            Text("CUMULATIVE NET P/L",fontSize=11.sp,color=muted,fontWeight=FontWeight.Bold)
                            Text(String.format(Locale.US,"%+.2f",animated),fontSize=32.sp,color=if(summary.netProfit>=0)mint else Color(0xFFFF7187),fontWeight=FontWeight.ExtraBold)
                            Text("Bukan jaminan hasil transaksi berikutnya",fontSize=11.sp,color=muted)
                        }
                    }
                }
                item{
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        MetricTile("WIN RATE",String.format(Locale.US,"%.1f%%",summary.winRate),mint,Modifier.weight(1f))
                        MetricTile("PROFIT FACTOR",if(summary.profitFactor>0)String.format(Locale.US,"%.2f",summary.profitFactor) else "—",gold,Modifier.weight(1f))
                    }
                }
                item{
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        MetricTile("CLOSED TRADES",summary.tradeCount.toString(),Color.White,Modifier.weight(1f))
                        MetricTile("MAX DRAWDOWN",String.format(Locale.US,"%.2f",summary.maxDrawdown),Color(0xFFFF9A72),Modifier.weight(1f))
                    }
                }
                item{
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        MetricTile("GROSS PROFIT",String.format(Locale.US,"%.2f",summary.grossProfit),mint,Modifier.weight(1f))
                        MetricTile("GROSS LOSS",String.format(Locale.US,"%.2f",summary.grossLoss),Color(0xFFFF7187),Modifier.weight(1f))
                    }
                }
                item{
                    Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(22.dp)){
                        Column(Modifier.padding(18.dp)){
                            Text("EQUITY CURVE",fontSize=13.sp,color=gold,fontWeight=FontWeight.Bold)
                            Spacer(Modifier.height(10.dp))
                            EquityCurve(summary.equityCurve,Modifier.fillMaxWidth().height(190.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("Kurva dihitung dari profit + komisi + swap transaksi tertutup yang tersimpan.",fontSize=11.sp,color=muted)
                        }
                    }
                }
                item{
                    Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(22.dp)){
                        Column(Modifier.padding(18.dp)){
                            Text("AI MARKET REPORT TERAKHIR",fontSize=13.sp,color=gold,fontWeight=FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            var expanded by remember{mutableStateOf(false)}
                            val shown=if(expanded)ai else ai.take(360)
                            Text(if(ai.isBlank())"Belum ada laporan AI tersimpan." else shown,color=Color(0xFFE3ECF8),fontSize=13.sp,lineHeight=19.sp)
                            if(ai.length>360){TextButton(onClick={expanded=!expanded}){Text(if(expanded)"RINGKAS" else "BACA SELENGKAPNYA",color=gold)}}
                            Text("Laporan tersimpan bukan sinyal live terbaru. Periksa waktu analisis sebelum mengambil keputusan.",fontSize=11.sp,color=muted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(title:String,value:String,tint:Color,modifier:Modifier=Modifier){
    Card(modifier=modifier,colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(20.dp)){
        Column(Modifier.padding(15.dp)){
            Text(title,fontSize=10.sp,color=muted,fontWeight=FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text(value,fontSize=20.sp,color=tint,fontWeight=FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun EquityCurve(values:List<Double>,modifier:Modifier=Modifier){
    Canvas(modifier){
        if(values.isEmpty())return@Canvas
        val left=10f;val right=size.width-8f;val top=12f;val bottom=size.height-12f
        val low=minOf(0.0,values.minOrNull()?:0.0);val high=maxOf(0.0,values.maxOrNull()?:0.0);val range=(high-low).coerceAtLeast(0.01)
        fun y(v:Double)=bottom-((v-low)/range).toFloat()*(bottom-top)
        for(i in 0..3){val yy=top+(bottom-top)*i/3f;drawLine(Color(0x334D6684),Offset(left,yy),Offset(right,yy),1f)}
        drawLine(gold,Offset(left,y(0.0)),Offset(right,y(0.0)),1.2f)
        val path=Path();val dx=(right-left)/(values.size-1).coerceAtLeast(1)
        values.forEachIndexed{i,v->val p=Offset(left+i*dx,y(v));if(i==0)path.moveTo(p.x,p.y)else path.lineTo(p.x,p.y)}
        drawPath(path,mint,style=Stroke(width=3.5f))
        val last=values.last();drawCircle(mint,6f,Offset(right,y(last)))
    }
}