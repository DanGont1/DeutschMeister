package com.deutschmeister.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sun.jna.platform.win32.Crypt32Util
import com.sun.jna.platform.win32.WinCrypt
import java.nio.file.Files
import java.nio.file.Path
import java.util.prefs.Preferences

internal object AzureSpeech {
    private val prefs=Preferences.userRoot().node("DeutschMeister/Desktop/AzureSpeech")
    private val cache=linkedMapOf<String,ByteArray>()
    private var bytes=0
    private var version=0
    fun region()=prefs.get("region","")
    fun hd()=prefs.getBoolean("hd",false)
    fun configured()=region().isNotEmpty()&&prefs.getByteArray("protected",null)!=null
    fun names()=if(configured())GermanSpeech.names(hd()).toList() else emptyList()
    @Synchronized fun configure(region:String,key:String,hd:Boolean){
        require(GermanSpeech.validRegion(region)){"Regionscode prüfen, z. B. westeurope"}
        if(key.isNotBlank()){
            require(key.matches(Regex("[a-zA-Z0-9._+/=-]{16,512}"))){"Schlüssel prüfen"}
            val plain=key.toByteArray()
            try{prefs.putByteArray("protected",Crypt32Util.cryptProtectData(plain,WinCrypt.CRYPTPROTECT_UI_FORBIDDEN))}
            finally{plain.fill(0)}
        }else require(configured()){"Azure Speech-Schlüssel fehlt"}
        prefs.put("region",region)
        prefs.putBoolean("hd",hd)
        resetCache()
    }
    @Synchronized fun disconnect(){
        prefs.remove("protected");prefs.remove("region");prefs.remove("hd");resetCache()
    }
    private fun resetCache(){version++;cache.clear();bytes=0;prefs.flush()}
    fun nativeRate(name:String)=GermanSpeech.online(name)&&!GermanSpeech.hd(name)
    fun playback(name:String,speed:Double)=if(nativeRate(name))1.0 else speed
    fun render(text:String,name:String,path:Path,speed:Double){
        val body=GermanSpeech.ssml(name,text,speed)
        val snapshot:Triple<Int,String,ByteArray> = synchronized(this){
            require(name in names()){"Microsoft Azure: Region, Schlüssel und HD-Freigabe prüfen"}
            cache[body]?.let{Files.write(path,it);return}
            Triple(version,region(),requireNotNull(prefs.getByteArray("protected",null)))
        }
        val plain=Crypt32Util.cryptUnprotectData(snapshot.third,WinCrypt.CRYPTPROTECT_UI_FORBIDDEN)
        val wav=try{GermanSpeech.fetch(snapshot.second,String(plain,Charsets.UTF_8),body)}
            finally{plain.fill(0)}
        synchronized(this){
            check(version==snapshot.first){"Azure-Einstellungen geändert"}
            if(wav.size<=32_000_000){
                while(bytes+wav.size>32_000_000)bytes-=cache.remove(cache.keys.first())!!.size
                bytes+=wav.size-(cache.put(body,wav)?.size?:0)
            }
        }
        Files.write(path,wav)
    }
}

@Composable internal fun AzureDialog(close:()->Unit,changed:()->Unit){
    var region by remember{mutableStateOf(AzureSpeech.region())}
    var key by remember{mutableStateOf("")}
    var hd by remember{mutableStateOf(AzureSpeech.hd())}
    var error by remember{mutableStateOf("")}
    AlertDialog(onDismissRequest=close,title={Text("Microsoft Azure Speech · Deutsch")},text={
        Column(Modifier.heightIn(max=400.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("Nur bei ausgewählten Azure-Stimmen wird der zu lesende Text an Microsoft gesendet. Je nach Tarif können Kosten entstehen. Für kostenlose Nutzung F0 in Azure prüfen.",fontSize=14.sp)
            OutlinedTextField(region,{region=it},singleLine=true,label={Text("Region der Ressource (z. B. westeurope)")})
            OutlinedTextField(key,{key=it},singleLine=true,visualTransformation=PasswordVisualTransformation(),
                label={Text(if(AzureSpeech.configured())"Neuer Schlüssel (optional)" else "Azure Speech-Schlüssel")})
            Text("Schlüssel lokal mit Windows verschlüsselt. Danach Stimme auswählen und Probe hören.",fontSize=13.sp)
            Row{
                Checkbox(hd,{hd=it})
                Text("Dragon HD erlauben · ggf. kostenpflichtig, regional begrenzt",fontSize=14.sp)
            }
            if(AzureSpeech.configured())TextButton({AzureSpeech.disconnect();changed()}){Text("Zugang löschen")}
            if(error.isNotEmpty())Text(error,color=MaterialTheme.colors.error)
        }
    },confirmButton={TextButton({
        runCatching{AzureSpeech.configure(region.trim().lowercase(),key.trim(),hd)}
            .onSuccess{changed()}.onFailure{error=if(it is IllegalArgumentException)it.message.orEmpty() else "Windows-Speicherung fehlgeschlagen"}
    }){Text("Speichern")}},dismissButton={TextButton(close){Text("Abbrechen")}})
}
