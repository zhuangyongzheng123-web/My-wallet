'use strict';
window.AppUpdateUI=(()=>{
 let state={status:'idle',autoCheck:true},available=false;
 const statusText=()=>({idle:'点击检查新版本',checking:'正在检查更新…',latest:'当前已是最新版本',available:`发现新版本 ${state.version||''}`,downloading:`正在下载 ${state.progress||0}%`,verifying:'正在校验安装包…',ready:'更新已下载，可以安装',permission:'需要允许安装应用',error:'检查失败，可以重试',downloadError:'下载或校验失败，可以重试'}[state.status]||'点击检查新版本');
 function action(name){try{if(typeof native?.[name]!=='function'){notify('请在 Android 应用中检查和安装更新');return}native[name]()}catch(_){notify('操作未完成，请稍后重试')}}
 function detail(){
  const focusedId=$('sheet-content').contains(document.activeElement)?document.activeElement.id:null;
  const busy=['checking','downloading','verifying'].includes(state.status),ready=['ready','permission'].includes(state.status);
  const downloadable=['available','downloadError'].includes(state.status);
  const actionLabel=ready?(state.status==='permission'?'继续安装':'安装更新'):downloadable?'下载更新':({checking:'正在检查',downloading:'正在下载',verifying:'正在校验'}[state.status]||'重新检查');
  $('sheet-content').innerHTML=`<div class="app-update-detail"><p class="app-update-version">${state.version?'新版本 '+escapeText(state.version):'当前版本 '+escapeText(state.currentVersion||'—')}</p><p class="app-update-detail-status" role="status">${escapeText(state.message||statusText())}</p>${state.bytes?`<p class="sheet-copy">安装包 ${(state.bytes/1024/1024).toFixed(1)} MB · 下载后由系统确认安装</p>`:''}${state.status==='downloading'?`<progress aria-label="更新下载进度" max="100" value="${Math.max(0,Math.min(100,Number(state.progress)||0))}"></progress>`:''}${state.notes?`<h3>本次更新</h3><p class="app-update-notes">${escapeText(state.notes)}</p>`:''}<div class="sheet-actions"><button type="button" id="app-update-dismiss">${busy?'后台继续':'稍后'}</button><button type="button" class="primary" id="app-update-action" ${busy?'disabled':''}>${actionLabel}</button></div></div>`;
  $('app-update-dismiss').onclick=closeSheet;
  $('app-update-action').onclick=()=>action(ready?'installAppUpdate':downloadable?'downloadAppUpdate':'checkAppUpdate');
  if(focusedId){const target=$(focusedId);if(target&&!target.disabled)target.focus({preventScroll:true});else $('app-update-dismiss').focus({preventScroll:true})}
 }
 function render(next){
  state=next||state;
  available=!!state.version&&['available','downloading','verifying','ready','permission','downloadError'].includes(state.status);
  $('app-update-current').textContent=state.currentVersion?'当前版本 '+state.currentVersion:'查看当前版本与更新';
  $('app-update-status').textContent=statusText();
  $('app-update-open').textContent=available?'查看更新':state.status==='checking'?'正在检查':'检查更新';
  $('app-update-auto').setAttribute('aria-checked',String(state.autoCheck!==false));
  $('app-update-auto').disabled=false;
  if($('sheet').open&&$('sheet').dataset.appUpdate==='true')detail();
 }
 $('app-update-open').onclick=()=>{
  showSheet('应用更新','');$('sheet').dataset.appUpdate='true';detail();
  if(['idle','latest','error'].includes(state.status))action('checkAppUpdate');
 };
 // The sheet is shared with the rest of the app; never replace another feature's content.
 new MutationObserver(()=>{if(!$('sheet').open)delete $('sheet').dataset.appUpdate}).observe($('sheet'),{attributes:true,attributeFilter:['open']});
 $('app-update-auto').onclick=()=>{
  if(typeof native?.setAutoUpdateCheck!=='function'){notify('请在 Android 应用中设置更新检查');return}
  try{$('app-update-auto').disabled=true;native.setAutoUpdateCheck(state.autoCheck===false)}catch(_){$('app-update-auto').disabled=false;notify('设置失败，请重试')}
 };
 const previous=window.LedgerUI.event;
 window.LedgerUI.event=function(type,data){if(type==='appUpdate')render(data);else previous.call(this,type,data)};
 try{if(native?.updateState)render(JSON.parse(native.updateState()));else render(state)}catch(_){render(state)}
 return {render};
})();
