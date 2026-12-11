package fr.sdinahet.k16remote

import android.app.Activity
import android.os.Bundle
import android.hardware.ConsumerIrManager
import android.widget.*
import android.view.ViewGroup
import android.graphics.Color

class MainActivity : Activity() {
 private val prefs by lazy { getSharedPreferences("codes", MODE_PRIVATE) }
 private val ir by lazy { getSystemService(CONSUMER_IR_SERVICE) as? ConsumerIrManager }
 private lateinit var status: TextView
 private val handler = android.os.Handler(android.os.Looper.getMainLooper())
 private var scanning = false
 private var powerActive = false
 override fun onPause() { powerActive=false; scanning=false; handler.removeCallbacksAndMessages(null); super.onPause() }
 private val keys = listOf("Power","Muet","BT","USB","TF","LINE IN","VOL+","Répétition 1","Retour","Lecture/Pause","Avance","Répétition 2","VOL-","30 min","60 min","1","2","3","4","5","6","7","8","9","0","Précédent","Suivant")
 private fun send(hz:Int, address:Int, command:Int, extended:Boolean) {
  try {
   val device = ir ?: error("Pas d'émetteur IR")
   require(device.hasIrEmitter()) { "Pas d'émetteur IR" }
   require(hz in 20000..60000 && address in 0..(if(extended) 65535 else 255) && command in 0..255)
   require(device.carrierFrequencies?.any { hz in it.minFrequency..it.maxFrequency } != false) { "Fréquence non supportée" }
   val bytes = intArrayOf(address and 255, if(extended) address shr 8 else address xor 255, command, command xor 255)
   val pattern = mutableListOf(9000,4500)
   for(b in bytes) for(i in 0..7) { pattern.add(560); pattern.add(if((b shr i and 1)==1) 1690 else 560) }
   pattern.add(560)
   device.transmit(hz,pattern.toIntArray())
   status.text = "Signal émis : %d Hz / %04X / %02X".format(hz,address,command)
  } catch(e:Exception) { status.text = "Erreur : "+e.message }
 }
 private fun power(hz:Int,address:Int,command:Int,extended:Boolean) {
  if(powerActive) return
  scanning=false
  handler.removeCallbacksAndMessages(null)
  val device=ir
  if(device==null || !device.hasIrEmitter()) { status.text="Aucun émetteur IR"; return }
  powerActive=true
  val start=android.os.SystemClock.uptimeMillis()
  send(hz,address,command,extended)
  status.text="Power : maintenir le téléphone face au K16 pendant 3 secondes"
  handler.postAtTime(object:Runnable {
   override fun run() {
    if(!powerActive) return
    val elapsed=android.os.SystemClock.uptimeMillis()-start
    if(elapsed>=3100) { powerActive=false; status.text="Power : émission terminée"; return }
    try { device.transmit(hz,intArrayOf(9000,2250,560)) }
    catch(e:Exception) { powerActive=false; status.text="Erreur : "+e.message; return }
    handler.postDelayed(this,100)
   }
  },start+108)
 }
 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(20,20,20,20) }
  val scroll=ScrollView(this).apply { addView(root) }; setContentView(scroll)
  fun label(s:String)=TextView(this).apply { text=s; textSize=16f; root.addView(this) }
  fun button(s:String, action:()->Unit)=Button(this).apply { text=s; setOnClickListener { action() }; root.addView(this) }
  fun field(s:String,v:String):EditText { label(s); return EditText(this).apply { setSingleLine(true); setText(v); root.addView(this) } }
  label("K16 Remote • IR expérimental")
  status=label(if(ir?.hasIrEmitter()==true) "Émetteur IR détecté" else "Aucun émetteur IR détecté")
  label("Télécommande — seuls les codes enregistrés sont émis")
  for(group in keys.chunked(3)) {
   val row=LinearLayout(this); root.addView(row)
   for(key in group) row.addView(Button(this).apply { text=if(key=="Power") "Power (3 s)" else key; setOnClickListener {
    val code=prefs.getString(key,null)
    if(code==null) status.text="Code non identifié : "+key
    else if(!powerActive) { val p=code.split(","); if(key=="Power") power(p[0].toInt(),p[1].toInt(),p[2].toInt(),p[3].toBoolean()) else send(p[0].toInt(),p[1].toInt(),p[2].toInt(),p[3].toBoolean()) }
   } },LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f))
  }
  label("Identification manuelle NEC — hypothèse non confirmée")
  val hz=field("Fréquence (Hz)","38000")
  val addr=field("Adresse hexadécimale","00")
  val cmd=field("Commande hexadécimale","00")
  val ext=CheckBox(this).apply { text="NEC étendu (adresse 16 bits)"; root.addView(this) }
  val target=Spinner(this).apply { adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,keys); root.addView(this) }
  fun values():Triple<Int,Int,Int> {
   val h=hz.text.toString().toInt(); val a=addr.text.toString().toInt(16); val c=cmd.text.toString().toInt(16)
   require(h in 20000..60000 && a in 0..(if(ext.isChecked) 65535 else 255) && c in 0..255) { "Valeurs hors limites" }
   return Triple(h,a,c)
  }
  val delay=field("Intervalle de recherche (ms)","1200")
  label("Recherche automatique sur une adresse NEC. Baisser le volume avant de commencer.")
  button("Arrêter la recherche") { powerActive=false; scanning=false; handler.removeCallbacksAndMessages(null); status.text="Recherche arrêtée : associer le dernier code si le K16 a réagi." }
  button("Démarrer la recherche") {
   if(!scanning && !powerActive) try {
    val(h,a,start)=values()
    val interval=delay.text.toString().toLong().coerceIn(800L,10000L)
    val extended=ext.isChecked
    require(ir?.hasIrEmitter()==true) { "Aucun émetteur IR" }
    require(ir?.carrierFrequencies?.any { h in it.minFrequency..it.maxFrequency } != false) { "Fréquence non supportée" }
    scanning=true
    var next=start
    handler.post(object:Runnable {
     override fun run() {
      if(!scanning) return
      if(next>255) { scanning=false; status.text="Recherche terminée"; return }
      hz.setText(h.toString()); addr.setText("%04X".format(a)); ext.isChecked=extended
      cmd.setText("%02X".format(next))
      send(h,a,next,extended)
      next++
      handler.postDelayed(this,interval)
     }
    })
   } catch(e:Exception) { scanning=false; status.text="Erreur : "+e.message }
  }
  button("Tester le code") { try { val (h,a,c)=values(); if(!powerActive) send(h,a,c,ext.isChecked) } catch(e:Exception){status.text="Valeurs invalides"} }
  button("Tester Power (3 s)") { try { val(h,a,c)=values(); power(h,a,c,ext.isChecked) } catch(e:Exception){status.text="Valeurs invalides"} }
  button("Commande suivante (+1)") { try { cmd.setText("%02X".format((cmd.text.toString().toInt(16)+1) and 255)) } catch(e:Exception){status.text="Commande invalide"} }
  button("Associer au bouton sélectionné") { try { powerActive=false; scanning=false; handler.removeCallbacksAndMessages(null); val(h,a,c)=values(); val key=target.selectedItem.toString(); prefs.edit().putString(key,"$h,$a,$c,${ext.isChecked}").apply(); status.text="Code enregistré : $key (à vérifier)" } catch(e:Exception){status.text="Valeurs invalides"} }
  button("Effacer le code sélectionné") { prefs.edit().remove(target.selectedItem.toString()).apply(); status.text="Code effacé" }
 }
}
