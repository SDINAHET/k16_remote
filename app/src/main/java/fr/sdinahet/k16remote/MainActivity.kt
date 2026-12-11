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
 override fun onPause() { window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); powerActive=false; scanning=false; handler.removeCallbacksAndMessages(null); super.onPause() }
 private val keys = listOf("Power","Muet","BT","USB","TF","LINE IN","VOL+","Répétition 1","Retour","Lecture/Pause","Avance","Répétition 2","VOL-","30 min","60 min","1","2","3","4","5","6","7","8","9","0","Précédent","Suivant")
 private fun send(hz:Int, address:Int, command:Int, extended:Boolean): Boolean {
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
   return true
  } catch(e:Exception) { status.text = "Erreur : "+e.message; return false }
 }
 private fun power(hz:Int,address:Int,command:Int,extended:Boolean) {
  if(powerActive) return
  scanning=false
  handler.removeCallbacksAndMessages(null)
  val device=ir
  if(device==null || !device.hasIrEmitter()) { status.text="Aucun émetteur IR"; return }
  powerActive=true
  val start=android.os.SystemClock.uptimeMillis()
  if(!send(hz,address,command,extended)) { powerActive=false; return }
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
  button("Bluetooth K16 — diagnostic") { startActivity(android.content.Intent(this,BleActivity::class.java)) }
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
   val h=hz.text.toString().trim().toInt(); val a=addr.text.toString().trim().removePrefix("0x").removePrefix("0X").toInt(16); val c=cmd.text.toString().trim().removePrefix("0x").removePrefix("0X").toInt(16)
   require(h in 20000..60000 && a in 0..(if(ext.isChecked) 65535 else 255) && c in 0..255) { "Valeurs hors limites" }
   return Triple(h,a,c)
  }
  val delay=field("Intervalle de recherche (ms)","1200")
  val multi=CheckBox(this).apply { text="Explorer toutes les adresses NEC standard"; root.addView(this) }
  val longScan=CheckBox(this).apply { text="Recherche Power : maintenir chaque code 3 secondes"; root.addView(this) }
  val history=mutableListOf<String>()
  val scanStatus=label("Scanner prêt")
  scanStatus.textSize=20f
  val progress=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply { root.addView(this,ViewGroup.LayoutParams(-1,-2)) }
  fun report(s:String) { scanStatus.text=s; status.text=s }
  label("Recherche expérimentale. Débrancher les autres appareils IR et baisser le volume.")
  fun stop() { scanning=false; powerActive=false; handler.removeCallbacksAndMessages(null); window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
  button("Arrêter la recherche") { stop(); report("Recherche arrêtée. Choisir un code récent ou associer le dernier.") }
  button("Historique des 30 derniers codes") {
   stop()
   val recent=history.asReversed().toTypedArray()
   android.app.AlertDialog.Builder(this).setTitle("Codes testés").setItems(recent) { _,i ->
    val p=recent[i].split(","); hz.setText(p[0]); addr.setText(p[1]); cmd.setText(p[2]); ext.isChecked=p[3].toBoolean()
   }.setNegativeButton("Fermer",null).show()
  }
  button("Reprendre le dernier code") {
   stop()
   val p=prefs.getString("_scan",null)?.split(",")
   if(p!=null && p.size==4) { hz.setText(p[0]); addr.setText(p[1]); cmd.setText(p[2]); ext.isChecked=p[3].toBoolean() }
  }
  button("Démarrer la recherche") {
   if(scanning || powerActive) { report("Une émission est déjà en cours. Appuyer sur Arrêter."); return@button }
   try {
    val(h,a,start)=values()
    val interval=delay.text.toString().trim().toLong().coerceIn(800L,10000L)
    val extended=ext.isChecked
    val all=multi.isChecked
    val hold=longScan.isChecked
    require(!all || !extended) { "Multi-adresses disponible en NEC standard uniquement" }
    val device=ir ?: error("Aucun émetteur IR")
    require(device.hasIrEmitter()) { "Aucun émetteur IR" }
    require(device.carrierFrequencies?.any { h in it.minFrequency..it.maxFrequency } != false) { "Fréquence non supportée" }
    scanning=true
    window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    progress.max=(if(all) 256-a else 1)*256-start
    progress.progress=0
    report("Recherche démarrée…")
    var address=a
    var next=start
    val last=if(all) 255 else a
    val runner=object:Runnable {
     override fun run() {
      if(!scanning) return
      if(next>255) { next=0; address++ }
      if(address>last) { stop(); report("Recherche terminée : "+progress.progress+" codes testés"); return }
      hz.setText(h.toString()); addr.setText("%04X".format(address)); ext.isChecked=extended
      cmd.setText("%02X".format(next))
      val record="%d,%04X,%02X,%b".format(h,address,next,extended)
      if(!send(h,address,next,extended)) { stop(); report(status.text.toString()); return }
      progress.progress=progress.progress+1
      report("Code %d / %d — adresse %04X, commande %02X".format(progress.progress,progress.max,address,next))
      history.add(record); if(history.size>30) history.removeAt(0)
      prefs.edit().putString("_scan",record).apply()
      next++
      if(!hold) handler.postDelayed(this,interval)
      else {
       val resume=this
       val begin=android.os.SystemClock.uptimeMillis()
       handler.postDelayed(object:Runnable {
        override fun run() {
         if(!scanning) return
         if(android.os.SystemClock.uptimeMillis()-begin>=3100) { handler.postDelayed(resume,interval); return }
         try { device.transmit(h,intArrayOf(9000,2250,560)); handler.postDelayed(this,100) }
         catch(e:Exception) { stop(); status.text="Erreur : "+e.message }
        }
       },40)
      }
     }
    }
    handler.post(runner)
   } catch(e:Exception) { stop(); report("Erreur : "+e.message) }
  }
  button("Tester le code") { try { val (h,a,c)=values(); if(!powerActive) send(h,a,c,ext.isChecked) } catch(e:Exception){status.text="Valeurs invalides"} }
  button("Tester Power (3 s)") { try { val(h,a,c)=values(); power(h,a,c,ext.isChecked) } catch(e:Exception){status.text="Valeurs invalides"} }
  button("Commande suivante (+1)") { try { cmd.setText("%02X".format((cmd.text.toString().toInt(16)+1) and 255)) } catch(e:Exception){status.text="Commande invalide"} }
  button("Associer au bouton sélectionné") { try { powerActive=false; scanning=false; handler.removeCallbacksAndMessages(null); val(h,a,c)=values(); val key=target.selectedItem.toString(); prefs.edit().putString(key,"$h,$a,$c,${ext.isChecked}").apply(); status.text="Code enregistré : $key (à vérifier)" } catch(e:Exception){status.text="Valeurs invalides"} }
  button("Effacer le code sélectionné") { prefs.edit().remove(target.selectedItem.toString()).apply(); status.text="Code effacé" }
 }
}
