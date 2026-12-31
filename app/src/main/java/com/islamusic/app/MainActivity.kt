package com.islamusic.app
import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.*
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import androidx.core.view.*
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlin.math.abs
data class Song(val id:Long,val title:String,val artist:String,val album:String,val folder:String,val path:String,val uri:Uri,val art:Uri,val duration:Long,val added:Long)
fun loadSongs(ctx:Context):List<Song>{
 val out=mutableListOf<Song>()
 val vols=if(Build.VERSION.SDK_INT>=29)MediaStore.getExternalVolumeNames(ctx) else setOf("external")
 for(v in vols){
  val col=MediaStore.Audio.Media.getContentUri(v)
  val proj=mutableListOf(MediaStore.Audio.Media._ID,MediaStore.Audio.Media.TITLE,MediaStore.Audio.Media.ARTIST,MediaStore.Audio.Media.ALBUM,MediaStore.Audio.Media.ALBUM_ID,MediaStore.Audio.Media.DURATION,MediaStore.Audio.Media.DATA,MediaStore.Audio.Media.DATE_ADDED)
  if(Build.VERSION.SDK_INT>=29)proj.add(MediaStore.Audio.Media.RELATIVE_PATH)
  try{ctx.contentResolver.query(col,proj.toTypedArray(),"${MediaStore.Audio.Media.IS_MUSIC} != 0",null,"${MediaStore.Audio.Media.TITLE} ASC")?.use{c->
   while(c.moveToNext()){
    val data=c.getString(6)?:"";val rel=if(Build.VERSION.SDK_INT>=29)c.getString(8)?:"" else ""
    val full=rel.trim('/').ifBlank{data.substringBeforeLast('/')}
    val folder=full.substringAfterLast('/').ifBlank{"Música"}
    out.add(Song(c.getLong(0),c.getString(1)?:"Sin título",c.getString(2)?:"Artista desconocido",c.getString(3)?:"Álbum desconocido",folder,full.ifBlank{folder},ContentUris.withAppendedId(col,c.getLong(0)),ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"),c.getLong(4)),c.getLong(5),c.getLong(7)))
   }}}catch(e:Exception){}
 }
 return out.distinctBy{it.uri}.sortedBy{it.title.lowercase()}
}
class MainActivity:ComponentActivity(){
 override fun onCreate(s:Bundle?){super.onCreate(s)
  WindowCompat.setDecorFitsSystemWindows(window,false)
  if(Build.VERSION.SDK_INT>=28)window.attributes.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
  WindowInsetsControllerCompat(window,window.decorView).apply{hide(WindowInsetsCompat.Type.statusBars());systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE}
  setContent{MaterialTheme(colorScheme=darkColorScheme()){App()}}
 }
}
@Composable fun BottomBar(tab:String,onTab:(String)->Unit){
 val items=listOf(Triple("Canciones","♫","Todas"),Triple("Me gusta","★","Me gusta"),Triple("Álbumes","▦","Álbumes"),Triple("Biblioteca","☰","Biblioteca"))
 Row(Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(28.dp)).background(Color.Black.copy(0.45f)).border(1.dp,Color.White.copy(0.25f),RoundedCornerShape(28.dp)).padding(vertical=8.dp),Arrangement.SpaceEvenly){
  for(item in items){
   val sel=tab==item.first
   val scale by animateFloatAsState(if(sel)1.35f else 1f,spring(Spring.DampingRatioMediumBouncy,Spring.StiffnessLow),label="i")
   Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.clickable{onTab(item.first)}.padding(horizontal=8.dp)){
    Text(item.second,fontSize=20.sp,color=if(sel)Color(0xFF29D8FF) else Color.Gray,modifier=Modifier.scale(scale))
    Text(item.third,fontSize=12.sp,color=if(sel)Color(0xFF29D8FF) else Color.Gray)
   }
  }
 }
}
@Composable fun MenuIcon(icon:String,color:Color,index:Int){
 val trans=rememberInfiniteTransition(label="m")
 val scale by trans.animateFloat(1f,1.18f,infiniteRepeatable(tween(650,delayMillis=index*120,easing=FastOutSlowInEasing),RepeatMode.Reverse),label="s")
 Box(Modifier.size(52.dp).clip(CircleShape).background(color.copy(0.25f)).border(1.dp,color.copy(0.7f),CircleShape),Alignment.Center){
  Text(icon,fontSize=24.sp,modifier=Modifier.scale(scale))
 }
}
@Composable fun ControlBtn(icon:String,size:Int,onClick:()->Unit){
 Box(Modifier.size(size.dp).clip(CircleShape).background(Color.Black).border(1.dp,Color.White.copy(0.6f),CircleShape).clickable{onClick()},Alignment.Center){
  Text(icon,color=Color.White,fontSize=(size/2).sp,fontWeight=FontWeight.Bold)
 }
}
@Composable fun App(){
 val ctx=LocalContext.current
 val perm=if(Build.VERSION.SDK_INT>=33)Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
 var granted by remember{mutableStateOf(ContextCompat.checkSelfPermission(ctx,perm)==PackageManager.PERMISSION_GRANTED)}
 var songs by remember{mutableStateOf<List<Song>>(emptyList())}
 val launcher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted=it}
 LaunchedEffect(Unit){if(!granted)launcher.launch(perm)}
 LaunchedEffect(granted){if(granted)songs=loadSongs(ctx)}
 DisposableEffect(granted){
  if(!granted)return@DisposableEffect onDispose{}
  val obs=object:ContentObserver(Handler(Looper.getMainLooper())){override fun onChange(b:Boolean){songs=loadSongs(ctx)}}
  ctx.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,true,obs)
  onDispose{ctx.contentResolver.unregisterContentObserver(obs)}
 }
 val prefs=remember{ctx.getSharedPreferences("isla",Context.MODE_PRIVATE)}
 var favs by remember{mutableStateOf(prefs.getStringSet("favs",emptySet())!!.map{it.toLong()}.toSet())}
 var plays by remember{mutableStateOf(prefs.getStringSet("plays",emptySet())!!.mapNotNull{val p=it.split(":");if(p.size==2)p[0].toLong() to p[1].toInt() else null}.toMap())}
 fun toggle(s:Song){favs=if(s.id in favs)favs-s.id else favs+s.id;prefs.edit().putStringSet("favs",favs.map{it.toString()}.toSet()).apply()}
 val player=remember{ExoPlayer.Builder(ctx).build()}
 DisposableEffect(Unit){onDispose{player.release()}}
 var queue by remember{mutableStateOf<List<Song>>(emptyList())}
 var current by remember{mutableStateOf<Song?>(null)}
 var playing by remember{mutableStateOf(false)}
 var pos by remember{mutableLongStateOf(0L)}
 var showPlayer by remember{mutableStateOf(false)}
 var tab by remember{mutableStateOf("Canciones")}
 var group by remember{mutableStateOf<String?>(null)}
 var query by remember{mutableStateOf("")}
 LaunchedEffect(current){while(true){pos=player.currentPosition;playing=player.isPlaying;val i=player.currentMediaItemIndex;if(i in queue.indices)current=queue[i];delay(500)}}
 fun play(list:List<Song>,start:Song){queue=list;current=start;plays=plays+(start.id to ((plays[start.id]?:0)+1));prefs.edit().putStringSet("plays",plays.map{"${it.key}:${it.value}"}.toSet()).apply();player.setMediaItems(list.map{MediaItem.fromUri(it.uri)},list.indexOf(start),0L);player.prepare();player.play();playing=true}
 if(!granted){Box(Modifier.fillMaxSize().background(Color.Black),Alignment.Center){Column(horizontalAlignment=Alignment.CenterHorizontally){Text("Isla Music necesita permiso",color=Color.White,modifier=Modifier.padding(24.dp));Button(onClick={launcher.launch(perm)}){Text("Dar permiso")}}};return}
 if(showPlayer&&current!=null){
  val s=current!!;var drag by remember{mutableFloatStateOf(0f)}
  Box(Modifier.fillMaxSize().background(Color.Black)){
   AsyncImage(s.art,null,Modifier.fillMaxSize().blur(60.dp),contentScale=ContentScale.Crop)
   Box(Modifier.fillMaxSize().background(Color.Black.copy(0.35f)))
   Column(Modifier.fillMaxSize()){
    Box(Modifier.padding(start=12.dp,end=12.dp,top=34.dp).pointerInput(s.id){detectHorizontalDragGestures(onDragStart={drag=0f},onHorizontalDrag={_,a->drag+=a},onDragEnd={if(abs(drag)>90f){if(drag<0)player.seekToNextMediaItem() else player.seekToPreviousMediaItem()};drag=0f})}){
     AsyncImage(s.art,null,Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(Color.DarkGray),contentScale=ContentScale.Crop)
     Text("⌄",color=Color.White,fontSize=34.sp,modifier=Modifier.clickable{showPlayer=false}.padding(start=14.dp,top=8.dp))
    }
    Spacer(Modifier.height(20.dp))
    Box(Modifier.fillMaxWidth().padding(horizontal=12.dp)){
     Column(Modifier.fillMaxWidth().padding(horizontal=44.dp),horizontalAlignment=Alignment.CenterHorizontally){
      Text(s.title,color=Color.White,fontSize=24.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center)
      Text(s.artist,color=Color.LightGray,maxLines=1,textAlign=TextAlign.Center)
     }
     Text(if(s.id in favs)"★" else "☆",color=Color.White,fontSize=34.sp,modifier=Modifier.align(Alignment.CenterEnd).clickable{toggle(s)})
    }
    Spacer(Modifier.height(22.dp))
    Column(Modifier.padding(horizontal=24.dp)){
     val frac=if(s.duration>0)(pos.toFloat()/s.duration).coerceIn(0f,1f) else 0f
     BoxWithConstraints(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(8.dp)).border(1.5.dp,Color.White,RoundedCornerShape(8.dp)).background(Color.Black.copy(0.4f)).pointerInput(s.id){
      detectTapGestures{off->player.seekTo(((off.x/size.width).coerceIn(0f,1f)*s.duration).toLong())}
     }){
      Box(Modifier.width(maxWidth*frac).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(Color.White))
     }
     Spacer(Modifier.height(6.dp))
     Row(Modifier.fillMaxWidth()){Text(fmt(pos),color=Color.White,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text(fmt(s.duration),color=Color.White,fontWeight=FontWeight.Bold)}
    }
    Spacer(Modifier.weight(1f))
    Row(Modifier.fillMaxWidth().padding(bottom=22.dp),Arrangement.Center,Alignment.CenterVertically){
     ControlBtn("⏮",56){player.seekToPreviousMediaItem()}
     Spacer(Modifier.width(28.dp))
     ControlBtn(if(playing)"⏸" else "▶",72){if(player.isPlaying)player.pause() else player.play();playing=!playing}
     Spacer(Modifier.width(28.dp))
     ControlBtn("⏭",56){player.seekToNextMediaItem()}
    }
    BottomBar(tab){tab=it;group=null;showPlayer=false}
   }
  }
  return
 }
 val base=when{
  group!=null->songs.filter{it.folder==group||it.path==group||it.album==group||it.artist==group}
  tab=="Me gusta"||tab=="Mejor puntuado"->songs.filter{it.id in favs}
  tab=="Cola"->queue
  tab=="Lo más reproducido"->songs.filter{(plays[it.id]?:0)>0}.sortedByDescending{plays[it.id]}
  tab=="Agregado recientemente"->songs.sortedByDescending{it.added}
  tab=="Pistas largas"->songs.filter{it.duration>=300000}.sortedByDescending{it.duration}
  else->songs
 }
 val search=group==null&&(tab=="Canciones"||tab=="Me gusta")
 val visible=if(!search||query.isBlank())base else base.filter{it.title.contains(query,true)||it.artist.contains(query,true)||it.album.contains(query,true)}
 Column(Modifier.fillMaxSize().background(Color(0xFF101014))){
  if(search){
   OutlinedTextField(value=query,onValueChange={query=it},placeholder={Text("🔍 Buscar canción, cantante o álbum")},singleLine=true,shape=RoundedCornerShape(28.dp),colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedContainerColor=Color(0xFF1C1C22),unfocusedContainerColor=Color(0xFF1C1C22),focusedBorderColor=Color.Transparent,unfocusedBorderColor=Color.Transparent),modifier=Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=10.dp))
  }
  if(group!=null)Text("‹ $group",color=Color.White,fontSize=24.sp,fontWeight=FontWeight.Bold,modifier=Modifier.clickable{group=null}.padding(start=16.dp,top=8.dp,bottom=8.dp))
  else if(!search)Text(tab,color=Color.White,fontSize=30.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(start=18.dp,top=8.dp,bottom=8.dp))
  Box(Modifier.weight(1f)){
   when{
    group==null&&tab=="Biblioteca"->{
     val menu=listOf(Triple("🎵","Todas las canciones","Canciones"),Triple("📁","Carpetas","Carpetas"),Triple("🌳","Estructura de carpetas","Estructura"),Triple("💿","Álbumes","Álbumes"),Triple("🎧","Cola","Cola"),Triple("🔥","Lo más reproducido","Lo más reproducido"),Triple("⭐","Mejor puntuado","Mejor puntuado"),Triple("🆕","Agregado recientemente","Agregado recientemente"),Triple("⏳","Pistas largas","Pistas largas"))
     val colors=listOf(Color(0xFF29D8FF),Color(0xFFFFC107),Color(0xFF4CAF50),Color(0xFFE91E63),Color(0xFF9C27B0),Color(0xFFFF5722),Color(0xFFFFEB3B),Color(0xFF00E676),Color(0xFF7C4DFF))
     LazyColumn{
      itemsIndexed(menu){i,m->
       Row(Modifier.fillMaxWidth().clickable{tab=m.third;group=null}.padding(horizontal=20.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
        MenuIcon(m.first,colors[i],i)
        Text(m.second,color=Color.White,fontSize=19.sp,modifier=Modifier.padding(start=18.dp))
        if(m.third=="Cola"&&queue.isEmpty())Text("  vacío",color=Color.Gray,fontSize=14.sp)
       }
      }
      item{Text("Isla Music",color=Color.Gray,fontSize=18.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth().padding(vertical=22.dp))}
     }
    }
    group==null&&tab=="Álbumes"->AlbumGrid(songs){group=it}
    group==null&&(tab=="Carpetas"||tab=="Estructura")->{
     val groups=songs.groupBy{if(tab=="Carpetas")it.folder else it.path}
     LazyColumn{items(groups.keys.sorted()){name->
      ListItem(leadingContent={Text(if(tab=="Carpetas")"📁" else "🌳",fontSize=26.sp)},headlineContent={Text(name,color=Color.White)},supportingContent={Text("${groups[name]!!.size} canciones",color=Color.Gray)},colors=ListItemDefaults.colors(containerColor=Color.Transparent),modifier=Modifier.clickable{group=name})
     }}
    }
    visible.isEmpty()->Text("No hay canciones aquí",color=Color.Gray,modifier=Modifier.padding(20.dp))
    else->LazyColumn{items(visible){s->
     ListItem(leadingContent={AsyncImage(s.art,null,Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(Color.DarkGray),contentScale=ContentScale.Crop)},headlineContent={Text(s.title,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis)},supportingContent={Text(s.artist,color=Color.Gray,maxLines=1)},trailingContent={Text(if(s.id in favs)"★" else "☆",color=Color.White,fontSize=26.sp,modifier=Modifier.clickable{toggle(s)})},colors=ListItemDefaults.colors(containerColor=Color.Transparent),modifier=Modifier.clickable{play(visible,s)})
    }}
   }
  }
  if(current!=null){
   Row(Modifier.fillMaxWidth().background(Color(0xFF1C1C22)).clickable{showPlayer=true}.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
    AsyncImage(current!!.art,null,Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),contentScale=ContentScale.Crop)
    Column(Modifier.weight(1f).padding(horizontal=12.dp)){Text(current!!.title,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis);Text(current!!.artist,color=Color.Gray,maxLines=1)}
    Text(if(playing)"⏸" else "▶",color=Color.White,fontSize=30.sp,modifier=Modifier.clickable{if(player.isPlaying)player.pause() else player.play();playing=!playing})
   }
  }
  if(group==null)BottomBar(tab){tab=it;group=null}
 }
}
@Composable fun AlbumGrid(songs:List<Song>,onClick:(String)->Unit){
 val albums=songs.groupBy{it.album}
 LazyVerticalGrid(GridCells.Fixed(2),contentPadding=PaddingValues(start=12.dp,end=12.dp,top=4.dp,bottom=12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  items(albums.keys.sorted()){album->
   Column(Modifier.clickable{onClick(album)}){
    AsyncImage(albums[album]!!.first().art,null,Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.DarkGray),contentScale=ContentScale.Crop)
    Text(album,color=Color.White,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.padding(top=6.dp))
    Text(albums[album]!!.first().artist,color=Color.Gray,maxLines=1)
   }
  }
  item(span={GridItemSpan(2)}){Text("Isla Music",color=Color.Gray,fontSize=18.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth().padding(vertical=22.dp))}
 }
}
fun fmt(ms:Long):String{val s=(ms/1000).coerceAtLeast(0);return "%d:%02d".format(s/60,s%60)}
