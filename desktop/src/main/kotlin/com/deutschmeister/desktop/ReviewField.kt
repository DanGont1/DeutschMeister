package com.deutschmeister.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import com.deutschmeister.core.InlineReview

/** Keep selection and composition local. Draft stores receive only plain text. */
internal class ReviewEditor(val expected:String,val mode:Int,initial:String){
    var draft=initial
    var field by mutableStateOf(TextFieldValue(initial))
    var review by mutableStateOf<InlineReview?>(null)
    var revision by mutableStateOf(0)
    var overwrite by mutableStateOf(false)
    val focus=FocusRequester()
    fun reset(value:String){
        draft=value
        field=TextFieldValue(value)
        review=null
        overwrite=false
    }
    fun check(requestFocus:Boolean=true){
        if(field.text.isBlank()||expected.isBlank())return
        if(review==null)review=InlineReview.guided(field.text,expected,mode)
        overwrite=true
        field=TextFieldValue(requireNotNull(review).text(),TextRange(0))
        revision++
        if(requestFocus)focus.requestFocus()
    }
    fun update(next:TextFieldValue,save:(String)->Unit){
        val old=field.text
        if(next.text==old){field=next;return}
        val engine=review
        if(engine==null){field=next;draft=next.text;save(draft);return}
        // Prefer the selection over a longest-prefix diff for repeated letters.
        val incoming=next.text
        var start=minOf(field.selection.min,next.selection.min,old.length,incoming.length)
        if(!old.regionMatches(0,incoming,0,start)){
            start=0
            while(start<old.length&&start<incoming.length&&old[start]==incoming[start])start++
        }
        var end=old.length
        var to=incoming.length
        while(end>start&&to>start&&old[end-1]==incoming[to-1]){end--;to--}
        while(start<end&&start<to&&old[start]==incoming[start])start++
        val consumed=engine.change(start,end-start,incoming.substring(start,to),
            overwrite&&next.composition==null&&field.selection.collapsed&&start==field.selection.start)
        field=if(consumed==0)next else TextFieldValue(engine.text(),TextRange(to))
        revision++
        if(engine.answer()!=draft){draft=engine.answer();save(draft)}
    }
}

@Composable internal fun rememberReview(key:Any?,text:String,expected:String,mode:Int=1):ReviewEditor{
    val editor=remember(key,expected,mode){ReviewEditor(expected,mode,text)}
    if(text!=editor.draft)editor.reset(text)
    return editor
}

private fun colors(engine:InlineReview,palette:Colors):VisualTransformation{
    val value=engine.text()
    val red=palette.error
    val annotated=buildAnnotatedString{
        append(value)
        var i=0
        while(i<value.length){
            val color=engine.color(i)
            val gap=engine.mark(i)
            var end=i+1
            while(!gap&&end<value.length&&engine.color(end)==color&&!engine.mark(end))end++
            addStyle(SpanStyle(color=when(color){
                InlineReview.WRONG->red
                InlineReview.RETYPED->palette.primary
                else->palette.onSurface
            },textDecoration=if(gap)TextDecoration.Underline else null,
                background=if(gap)Color(0x66D74444) else Color.Unspecified),i,end)
            i=end
        }
    }
    return VisualTransformation{source->
        TransformedText(if(source.text==value)annotated else source,OffsetMapping.Identity)
    }
}

@Composable internal fun ReviewField(editor:ReviewEditor,save:(String)->Unit,label:String,
    modifier:Modifier=Modifier.fillMaxWidth(),maxLines:Int=9,enabled:Boolean=true){
    val engine=editor.review
    val palette=MaterialTheme.colors
    val style=remember(engine,editor.revision,palette.isLight){if(engine==null)VisualTransformation.None else colors(engine,palette)}
    OutlinedTextField(value=editor.field,onValueChange={editor.update(it,save)},
        label={Text(label)},modifier=modifier.focusRequester(editor.focus),
        enabled=enabled,minLines=1,maxLines=maxLines,visualTransformation=style)
}

@Composable internal fun ReviewStatus(editor:ReviewEditor){
    val engine=editor.review?:return
    val summary=remember(engine,editor.revision){engine.status()}
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
        Text(summary,modifier=Modifier.weight(1f),fontSize=13.sp,
            color=if(engine.complete())MaterialTheme.colors.primary else MaterialTheme.colors.onSurface)
        TextButton({editor.overwrite=!editor.overwrite;editor.focus.requestFocus()}){
            Text(if(editor.overwrite)"Überschreiben ✓" else "Einfügen ✓")
        }
    }
}
