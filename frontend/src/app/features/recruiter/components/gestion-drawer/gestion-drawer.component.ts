import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, HostListener, OnDestroy, OnInit, inject, input, output, signal, computed } from '@angular/core';
import { FormsModule, ReactiveFormsModule, FormBuilder, Validators } from '@angular/forms';
import { A11yModule } from '@angular/cdk/a11y';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, forkJoin, of, timeout } from 'rxjs';
import { HttpErrorResponse } from '@angular/common/http';
import { EmpleadoAccesoResponse, RecruiterPostulantesService } from '../../services/recruiter-postulantes.service';
import { RecruitmentRealtimeService } from '../../../../core/services/recruitment-realtime.service';
import { PostulacionResponse } from '../../../../shared/models/recruitment/postulacion-response';
import { CatalogoTipificacionResponse } from '../../../../shared/models/recruitment/catalogo-tipificacion-response';
import { EventoResponse } from '../../../../shared/models/recruitment/evento-response';
import { GrupoCapacitacionResponse } from '../../../../shared/models/recruitment/grupo-capacitacion-response';
import { GestionAccion, GestionReclutamiento, GestionRequest, HorarioMeet } from '../../../../shared/models/recruitment/gestion-reclutamiento';
import { ActualizarDatosPostulanteRequest } from '../../../../shared/models/recruitment/actualizar-datos-postulante-request';
import { ActualizarDatosOperativosPostulacionRequest } from '../../../../shared/models/recruitment/actualizar-datos-operativos-postulacion-request';
import { buildTelUrl, buildWhatsAppUrl, normalizeUsermeta } from '../../../../shared/utils/phone-link';

@Component({
 selector:'app-gestion-reclutamiento-drawer',
 imports:[FormsModule,ReactiveFormsModule,A11yModule],
 templateUrl:'./gestion-drawer.component.html',
 styleUrl:'./gestion-drawer.component.scss',
 changeDetection:ChangeDetectionStrategy.OnPush
})
export class GestionDrawerComponent implements OnInit, OnDestroy {
 readonly postulacion=input.required<PostulacionResponse>();
 readonly meetContext=input(false);
 readonly contactOnly=input(false);
 readonly closed=output<void>();
 readonly saved=output<void>();
 readonly meetAgendaRequested=output<string>();
 readonly bajaRequested=output<void>();
 private readonly api=inject(RecruiterPostulantesService);
 private readonly realtime=inject(RecruitmentRealtimeService);
 private readonly destroyRef=inject(DestroyRef);
 private readonly element=inject(ElementRef<HTMLElement>);
 private readonly fb=inject(FormBuilder);
 readonly state=signal<GestionReclutamiento|null>(null);
 readonly catalog=signal<CatalogoTipificacionResponse|null>(null);
 readonly groups=signal<GrupoCapacitacionResponse[]>([]);
 readonly meetSlots=signal<HorarioMeet[]>([]);
 readonly meetSlotsLoading=signal(false);
 readonly events=signal<EventoResponse[]>([]);
 readonly responsibleEmployees=signal<Record<number,EmpleadoAccesoResponse>>({});
 readonly historyPage=signal(0);
 readonly historyPages=signal(0);
 readonly historyLoading=signal(false);
 readonly panel=signal<'gestion'|'datos'|'historial'>('gestion');
 readonly action=signal<GestionAccion|null>(null);
 readonly contactResult=signal<'sin'|'con'|'no'|null>(null);
 readonly loading=signal(true);
 readonly busy=signal(false);
 readonly error=signal('');
 readonly invalidField=signal('');
 readonly message=signal('');
 readonly dataMessage=signal('');
 readonly dataError=signal('');
 readonly dataSaving=signal(false);
 readonly stale=signal(false);
 readonly confirmation=signal<'close'|'submit'|'change'|null>(null);
 private pendingAction:GestionAccion|null=null;
 private pendingContact:'sin'|'con'|'no'|null=null;
 readonly contacting=signal<'LLAMADA'|'WHATSAPP'|null>(null);
 readonly contacted=signal<'LLAMADA'|'WHATSAPP'|null>(null);
 readonly contactAttempt=signal<{channel:'LLAMADA'|'WHATSAPP';at:string}|null>(null);
 readonly p=computed(()=>{
  const input=this.postulacion();
  const loaded=this.state()?.postulacion;
  if(!loaded)return input;
  // Al abrir desde la agenda, la respuesta de gestión puede llegar con un
  // postulante parcial. Conservamos la identidad que ya tenemos en la fila
  // para no dejar el encabezado vacío ni perder los canales de contacto.
  if(this.contactOnly()&&!this.hasCandidateIdentity(loaded.postulante))return {...loaded,postulante:input.postulante};
  return loaded;
 });
 readonly candidate=computed(()=>this.hasCandidateIdentity(this.p().postulante)?this.p().postulante:this.postulacion().postulante);
 readonly pending=computed(()=>this.state()?.actividades.find(a=>a.estado==='PENDIENTE'));
 readonly pendingMeet=computed(()=>{const next=this.pending();return next?.tipo==='ENTREVISTA'&&next.modalidad==='MEET';});
 readonly blacklisted=computed(()=>!!this.p().postulante.esListaNegra);
 readonly active=computed(()=>!this.blacklisted()&&!!this.state()?.accionesDisponibles.length);
 readonly canContact=computed(()=>!this.blacklisted()&&(this.active()||this.contactOnly()));
 readonly canEditDatos=computed(()=>!this.blacklisted()&&this.p().etapa==='RECLUTAMIENTO');
 readonly canRequestBaja=computed(()=>this.p().estado!=='CERRADA' && !!this.state());
 readonly hasPhone=computed(()=>this.hasContactValue(this.candidate().numeroExclusivoLlamadas)||this.hasContactValue(this.candidate().celular));
 readonly hasWhatsApp=computed(()=>this.hasContactValue(this.candidate().celular)||!!normalizeUsermeta(this.candidate().usuarioMeta));
 readonly datosIncomplete=computed(()=>{
  const candidate=this.candidate();
  return [candidate.nombres,candidate.apellidos,candidate.tipoDocumento,candidate.documento,candidate.celular]
   .some(value=>!value||!value.trim());
 });
 readonly canEditPersonalData=computed(()=>this.canEditDatos()&&this.datosIncomplete());
 readonly canEditPostulationData=computed(()=>this.canEditDatos());
 readonly form=this.fb.nonNullable.group({
  fechaHoraGestion:[this.now(),Validators.required], modalidadContacto:['LLAMADA',Validators.required],
  motivo:[''], observacion:['',Validators.maxLength(2000)], programarReintento:[false],
  fechaHoraActividad:[''], modalidadActividad:['LLAMADA'], referencia:[''], idGrupoCapacitacion:[0],
  fechaMeet:[''], fechaMeetText:[''], idHorarioMeet:[0], idSesionMeet:[0]
 });
 readonly datosForm=this.fb.nonNullable.group({
  nombres:[''],apellidos:[''],tipoDocumento:[''],documento:[''],celular:[''],usuarioMeta:[''],fechaNacimiento:['']
 });
 readonly postulationForm=this.fb.nonNullable.group({
  horario:[''],modalidad:[''],numeroExclusivoLlamadas:['']
 });
 readonly changed=signal(0);
 readonly meetBooking=computed(()=>{this.changed();return ['AGENDAR_MEET','REPROGRAMAR_MEET'].includes(this.action()??'');});
 readonly scheduled=computed(()=>{this.changed();return ['AGENDAR','REPROGRAMAR'].includes(this.action()??'')||(this.action()==='SEGUIMIENTO'&&this.form.controls.programarReintento.value);});
 private hasCandidateIdentity(candidate:PostulacionResponse['postulante']|null|undefined):boolean {
  if(!candidate)return false;
  return [candidate.nombres,candidate.apellidos,candidate.documento,candidate.celular,candidate.usuarioMeta]
   .some(value=>typeof value==='string'&&value.trim().length>0);
 }
  showManualManagementDetails(action:GestionAccion):boolean {
   // La gestión empieza desde Llamar o WhatsApp. La fecha/canal del contacto
   // son automáticos; solo la próxima actividad mantiene fecha y hora editables.
   return false;
  }
 readonly reasons=computed(()=>{
  const code=this.action()==='NO_CONTACTO'?'SIN_CONTACTO':this.action()==='RECHAZAR'?'RECHAZADO':'NO_INTERESADO';
  return this.catalog()?.tipificaciones.find(t=>t.codigo===code)?.subtipificaciones
   .filter(s=>s.alcance==='GENERAL'||this.p().puestoObjetivo==='ASESOR_VENTAS')??[];
 });
 readonly cta=computed(()=>this.busy()?'Procesando…':this.action()==='NO_CONTACTO'?'Registrar contacto':this.title(this.action()));
 ngOnInit():void {
  this.setDrawerOpen(true);
  this.form.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(()=>{this.changed.update(v=>v+1);this.error.set('');this.invalidField.set('');});
  this.load();
  this.realtime.watchTopic('/topic/postulaciones').pipe(takeUntilDestroyed(this.destroyRef)).subscribe(()=>{
   if(this.busy()) return;
   this.api.obtenerGestion(this.p().id).pipe(timeout(15000),takeUntilDestroyed(this.destroyRef)).subscribe({
    next:s=>{
     if(s.revision!==this.state()?.revision||s.postulacion.updatedAt!==this.p().updatedAt||s.postulacion.etapa!==this.p().etapa||s.postulacion.estado!==this.p().estado) {
      if(this.form.dirty||this.action()) this.stale.set(true);
      else this.state.set(s);
     }
     this.loadHistory();
    },error:()=>{this.stale.set(true);}
   });
  });
  this.realtime.watchTopic('/topic/grupos-capacitacion').pipe(takeUntilDestroyed(this.destroyRef)).subscribe(()=>this.loadGroups());
 }
 ngOnDestroy():void {
  this.setDrawerOpen(false);
 }
 private setDrawerOpen(open:boolean):void {
  const document=this.element.nativeElement.ownerDocument;
  if(!document)return;
  document.body.classList.toggle('recruiter-drawer-open',open);
  document.dispatchEvent(new CustomEvent('recruiter-drawer-toggle',{detail:open}));
 }
 load():void {
  this.loading.set(true);this.error.set('');
  forkJoin({state:this.api.obtenerGestion(this.postulacion().id),catalog:this.api.obtenerCatalogoReclutamiento()})
   .pipe(timeout(15000),takeUntilDestroyed(this.destroyRef)).subscribe({
    next:r=>{this.state.set(r.state);this.syncDatosForm(r.state.postulacion);this.catalog.set(r.catalog);this.loading.set(false);this.stale.set(false);if(r.state.accionesDisponibles.includes('ASIGNAR_GRUPO'))this.loadGroups();},
    error:e=>{this.error.set(this.errorText(e));this.loading.set(false);}
   });
  this.loadMeetSlots();this.loadHistory();
 }
 loadGroups():void {
  const negocio = this.p().negocio;
  if (!negocio) {
   this.groups.set([]);
   this.error.set('No se puede cargar grupos sin negocio asociado.');
   return;
  }
  this.api.listarGruposCapacitacionAbiertos(negocio as 'WIN'|'CLARO').pipe(timeout(15000),takeUntilDestroyed(this.destroyRef)).subscribe({
   next:r=>this.groups.set(r.content),error:()=>this.error.set('No se pudieron cargar los grupos. Pulsa Actualizar grupos para reintentar.')
  });
 }
 loadMeetSlots():void {
  const negocio=this.p().negocio;
  if(!negocio){this.meetSlots.set([]);return;}
  this.meetSlotsLoading.set(true);
  this.api.listarHorariosMeet(negocio).pipe(timeout(15000),takeUntilDestroyed(this.destroyRef)).subscribe({
   next:r=>{this.meetSlots.set(r);this.meetSlotsLoading.set(false);},
   error:()=>{this.meetSlots.set([]);this.meetSlotsLoading.set(false);}
  });
 }
 loadHistory(page=0):void {
  this.historyLoading.set(true);
  this.api.listarEventos(this.postulacion().id,page).pipe(timeout(15000),takeUntilDestroyed(this.destroyRef)).subscribe({
   next:r=>{
    this.events.set(r.content);this.historyPage.set(r.page);this.historyPages.set(r.totalPages);this.historyLoading.set(false);
    this.loadResponsibleEmployees([
     ...r.content.map(event=>event.idEmpleadoResponsable),
     ...(this.state()?.actividades??[]).map(activity=>activity.responsableId)
    ]);
   },error:()=>{this.historyLoading.set(false);this.error.set('No se pudo cargar el historial. Puedes reintentar la carga.');}
  });
 }
 private loadResponsibleEmployees(ids:Array<number|null|undefined>):void {
  const missingIds=[...new Set(ids.filter((id):id is number=>typeof id==='number'&&Number.isInteger(id)&&id>0))]
   .filter(id=>!this.responsibleEmployees()[id]);
  if(!missingIds.length)return;
  forkJoin(missingIds.map(id=>this.api.obtenerAccesoEmpleado(id).pipe(catchError(()=>of(null))))).pipe(
   timeout(15000),takeUntilDestroyed(this.destroyRef)
  ).subscribe(employees=>this.responsibleEmployees.update(current=>employees.filter((employee):employee is EmpleadoAccesoResponse=>!!employee)
   .reduce<Record<number,EmpleadoAccesoResponse>>((directory,employee)=>({...directory,[employee.empleadoId]:employee}),{...current})));
 }
 can(a:GestionAccion):boolean{return !!this.state()?.accionesDisponibles.includes(a);}
 chooseContact(value:'sin'|'con'|'no'):void {
  this.requestAction(value==='sin'?'NO_CONTACTO':value==='no'?'NO_INTERESADO':null,value);
 }
 choose(a:GestionAccion|null):void {
  this.requestAction(a,this.contactResult());
 }
 requestAction(a:GestionAccion|null,contact:'sin'|'con'|'no'|null):void {
  if(this.busy())return;
  if(this.form.dirty&&a!==this.action()) {
   this.pendingAction=a;this.pendingContact=contact;this.confirmation.set('change');return;
  }
  this.applyAction(a,contact);
 }
 confirmChange():void {this.reset();this.applyAction(this.pendingAction,this.pendingContact);}
 private applyAction(a:GestionAccion|null,contact:'sin'|'con'|'no'|null):void {
  this.contactResult.set(contact);
  this.action.set(a);this.message.set('');this.error.set('');
  this.form.patchValue({motivo:'',idGrupoCapacitacion:0,programarReintento:false});
  if(a==='REPROGRAMAR'&&this.pending()) this.form.patchValue({modalidadActividad:this.pending()!.modalidad,referencia:this.pending()!.referencia??''});
  if(['AGENDAR_MEET','REPROGRAMAR_MEET'].includes(a??'')) this.loadMeetSlots();
  this.changed.update(v=>v+1);
 }
 cancel():void {
  this.requestAction(null,null);
 }
 reset():void {
  this.form.reset({fechaHoraGestion:this.now(),modalidadContacto:'LLAMADA',motivo:'',observacion:'',programarReintento:false,fechaHoraActividad:'',modalidadActividad:'LLAMADA',referencia:'',idGrupoCapacitacion:0,fechaMeet:'',fechaMeetText:'',idHorarioMeet:0,idSesionMeet:0});
  this.action.set(null);this.contactResult.set(null);this.contactAttempt.set(null);this.contacted.set(null);this.error.set('');this.confirmation.set(null);
 }
 close():void {if(this.busy())return;if(this.form.dirty||this.action()||this.contactResult())this.confirmation.set('close');else this.closed.emit();}
 closeFromScrim(event:MouseEvent):void {if(event.target!==event.currentTarget)return;this.close();}
 confirmClose():void {this.closed.emit();}
 @HostListener('document:keydown.escape',['$event'])
 escape(event:Event):void {event.preventDefault();if(this.confirmation())this.confirmation.set(null);else this.close();}
 @HostListener('window:beforeunload',['$event'])
 beforeUnload(event:BeforeUnloadEvent):void {if(this.form.dirty){event.preventDefault();event.returnValue='';}}
 reloadContext():void {this.stale.set(false);this.load();this.message.set('Contexto actualizado. Revisa tu borrador antes de guardar.');}
 syncDatosForm(postulacion=this.p()):void {
  const candidate=postulacion.postulante;
  this.datosForm.reset({
   nombres:candidate.nombres||'',apellidos:candidate.apellidos||'',tipoDocumento:candidate.tipoDocumento||'',documento:candidate.documento||'',
   celular:candidate.celular||'',usuarioMeta:normalizeUsermeta(candidate.usuarioMeta),fechaNacimiento:candidate.fechaNacimiento||''
  });
  this.postulationForm.reset({
   horario:postulacion.horario||'',modalidad:postulacion.modalidad||'',numeroExclusivoLlamadas:candidate.numeroExclusivoLlamadas||''
  });
  this.dataMessage.set('');this.dataError.set('');
 }
 canEditPersonalField(field:'nombres'|'apellidos'|'tipoDocumento'|'documento'|'celular'|'usuarioMeta'|'fechaNacimiento'):boolean {
  if(!this.canEditPersonalData())return false;
  const value=this.candidate()[field];
  return typeof value!=='string'||!value.trim();
 }
 saveDatos():void {
  if(this.dataSaving()||!this.canEditPersonalData())return;
  const value=this.datosForm.getRawValue();
  const tipoDocumento=value.tipoDocumento||null;const documento=value.documento.trim()||null;
  if((tipoDocumento===null)!==(documento===null)){this.dataError.set('Tipo y número de documento deben completarse juntos.');return;}
  const request:ActualizarDatosPostulanteRequest={
   nombres:value.nombres.trim()||null,apellidos:value.apellidos.trim()||null,tipoDocumento,documento,
   celular:value.celular.trim()||null,numeroExclusivoLlamadas:this.candidate().numeroExclusivoLlamadas||null,
   usuarioMeta:normalizeUsermeta(value.usuarioMeta)||null,fechaNacimiento:value.fechaNacimiento||null
  };
  this.dataSaving.set(true);this.dataError.set('');this.dataMessage.set('');
  this.api.actualizarDatosPostulante(this.p().id,request).pipe(timeout(15000),takeUntilDestroyed(this.destroyRef)).subscribe({
   next:saved=>{const current=this.state();if(current)this.state.set({...current,postulacion:saved});this.syncDatosForm(saved);this.dataSaving.set(false);this.dataMessage.set('Datos personales guardados');this.message.set('Ficha actualizada');this.loadHistory();this.saved.emit();},
   error:e=>{this.dataSaving.set(false);this.dataError.set(this.errorText(e));}
  });
 }
 saveDatosOperativos():void {
  if(this.dataSaving()||!this.canEditPostulationData())return;
  const value=this.postulationForm.getRawValue();
  const numero=value.numeroExclusivoLlamadas.trim();
  if(!value.horario||!value.modalidad){this.dataError.set('Selecciona el turno y la modalidad de la postulación.');return;}
  if(numero&&!/^9\d{8}$/.test(numero)){this.dataError.set('El número exclusivo de llamadas debe tener 9 dígitos y comenzar en 9.');return;}
  const request:ActualizarDatosOperativosPostulacionRequest={
   horario:value.horario,modalidad:value.modalidad,numeroExclusivoLlamadas:numero||null
  };
  this.dataSaving.set(true);this.dataError.set('');this.dataMessage.set('');
  this.api.actualizarDatosOperativos(this.p().id,request).pipe(timeout(15000),takeUntilDestroyed(this.destroyRef)).subscribe({
   next:saved=>{const current=this.state();if(current)this.state.set({...current,postulacion:saved});this.syncDatosForm(saved);this.dataSaving.set(false);this.dataMessage.set('Datos operativos guardados');this.message.set('Ficha actualizada');this.loadHistory();this.saved.emit();},
   error:e=>{this.dataSaving.set(false);this.dataError.set(this.errorText(e));}
  });
 }
 validate():boolean {
  const a=this.action();const r=this.form.getRawValue();
  this.form.markAllAsTouched();
  const meet=['AGENDAR_MEET','REPROGRAMAR_MEET'].includes(a??'');
  let error='';let field='';
  if(!a||!this.can(a)) {error='Selecciona una acción disponible para esta postulación.';}
  else if(['NO_CONTACTO','SEGUIMIENTO','AGENDAR_MEET','REPROGRAMAR_MEET','NO_INTERESADO'].includes(a??'')&&!this.contactAttempt()) {error='Inicia el contacto con Llamar o WhatsApp para registrar la hora y el canal automáticamente.';field='contactAttempt';}
  else if(a!=='NO_CONTACTO'&&this.showManualManagementDetails(a!)&&!r.fechaHoraGestion) {error='Indica cuándo ocurrió esta gestión.';field='fechaHoraGestion';}
  else if(['NO_CONTACTO','NO_INTERESADO','RECHAZAR'].includes(a)&&!r.motivo) {error='Selecciona el motivo del resultado.';field='motivo';}
  else if(r.observacion.length>2000) {error='La observación admite hasta 2000 caracteres.';field='observacion';}
  else if(meet&&!this.parseMeetDate(r.fechaMeetText)) {error='Indica una fecha válida en formato dd/mm/aaaa.';field='fechaMeetText';}
  else if(meet&&!Number(r.idHorarioMeet)) {error='Selecciona un horario disponible.';field='idHorarioMeet';}
  else if(this.scheduled()&&(!r.fechaHoraActividad||!r.modalidadActividad)) {error='Indica fecha, hora y canal de la próxima llamada.';field=!r.fechaHoraActividad?'fechaHoraActividad':'modalidadActividad';}
  else if(this.scheduled()&&new Date(r.fechaHoraActividad).getTime()<=Date.now()) {error='La próxima llamada debe estar en el futuro.';field='fechaHoraActividad';}
  else if(a==='ASIGNAR_GRUPO'&&!Number(r.idGrupoCapacitacion)) {error='Selecciona un grupo abierto para asignar.';field='idGrupoCapacitacion';}
  this.invalidField.set(error?field:'');this.error.set(error);
  if(error)queueMicrotask(()=>{
   const target=this.element.nativeElement.querySelector(field==='contactAttempt'?'[data-contact-attempt]':field?'[formControlName="'+field+'"]':'[role="alert"]');
   target?.scrollIntoView({block:'center',behavior:'smooth'});(target as HTMLElement|null)?.focus?.({preventScroll:true});
  });
  return !error;
 }
 submit():void {
  if(this.busy()||this.stale()||!this.validate())return;
  if(['APROBAR','RECHAZAR','NO_INTERESADO'].includes(this.action()!))this.confirmation.set('submit');
  else this.persist();
 }
 persist():void {
  if(!this.validate()||this.busy()||this.stale())return;
  this.confirmation.set(null);this.busy.set(true);this.message.set('');
  const r=this.form.getRawValue();
  const attempt=this.contactAttempt();
  const action=this.action()!;
  const meet=['AGENDAR_MEET','REPROGRAMAR_MEET'].includes(action);
  const automaticManagement=['ASISTIO_MEET','INASISTENCIA','EVALUAR','APROBAR','RECHAZAR','CANCELAR_CITA','ASIGNAR_GRUPO'].includes(action);
  const fechaHoraGestion=automaticManagement?this.nowWithSeconds():(attempt?.at??r.fechaHoraGestion)||this.nowWithSeconds();
  const payload:GestionRequest={accion:action,revision:this.state()!.revision,
   fechaHoraGestion,
   modalidadContacto:attempt&&['NO_CONTACTO','SEGUIMIENTO','AGENDAR_MEET','REPROGRAMAR_MEET','NO_INTERESADO'].includes(action)?attempt.channel:meet||['ASISTIO_MEET','INASISTENCIA','EVALUAR','APROBAR','RECHAZAR','ASIGNAR_GRUPO'].includes(action)?'MEET':r.modalidadContacto,
   observacion:r.observacion.trim(),motivo:r.motivo||null,
   fechaHoraActividad:this.scheduled()?r.fechaHoraActividad:null,modalidadActividad:this.scheduled()?r.modalidadActividad:null,
   referencia:this.scheduled()?r.referencia.trim()||null:null,idGrupoCapacitacion:action==='ASIGNAR_GRUPO'?Number(r.idGrupoCapacitacion):null,
   fechaMeet:meet?this.parseMeetDate(r.fechaMeetText):null,idHorarioMeet:meet?Number(r.idHorarioMeet):null,idSesionMeet:meet?Number(r.idSesionMeet)||null:null};
  this.api.registrarGestion(this.p().id,payload).pipe(timeout(15000),takeUntilDestroyed(this.destroyRef)).subscribe({
   next:s=>{this.state.set(s);this.busy.set(false);this.reset();this.message.set(s.ultimoResultado??'Gestión guardada');this.loadHistory();this.saved.emit();this.closed.emit();},
   error:(e:HttpErrorResponse)=>{this.busy.set(false);this.error.set(this.errorText(e));if(e.status===409)this.stale.set(true);}
  });
 }
 contact(channel:'LLAMADA'|'WHATSAPP'):void {
  if(this.busy()||!this.canContact())return;
  const candidate=this.p().postulante;
  const url=channel==='LLAMADA'
   ?buildTelUrl('',candidate.numeroExclusivoLlamadas||candidate.celular)
   :buildWhatsAppUrl('',candidate.celular,candidate.usuarioMeta);
  if(!url){this.error.set(channel==='LLAMADA'?'Registra un celular o número exclusivo para habilitar llamadas.':'Registra un celular o usuario Meta para abrir WhatsApp.');return;}
  const hadDraft=this.form.dirty;
  this.busy.set(true);this.contacting.set(channel);this.contacted.set(null);this.error.set('');this.message.set('');
  this.api.registrarContacto(this.p().id,{modalidadContacto:channel,fechaHoraGestion:this.now(),observacion:'Intento iniciado por '+this.label(channel)})
   .pipe(timeout(15000),takeUntilDestroyed(this.destroyRef)).subscribe({
   next:r=>{this.busy.set(false);this.contacting.set(null);this.contacted.set(channel);this.contactAttempt.set({channel:r.modalidadContacto,at:r.fechaHoraGestion});this.message.set('Intento registrado. Indica el resultado de la comunicación.');this.form.patchValue({modalidadContacto:r.modalidadContacto,fechaHoraGestion:r.fechaHoraGestion});if(!hadDraft)this.form.markAsPristine();this.loadHistory();
     window.open(url,'_blank','noopener,noreferrer');},
    error:e=>{this.busy.set(false);this.contacting.set(null);this.error.set(this.errorText(e));}
   });
 }
 displayName():string {const candidate=this.candidate();const name=[candidate.nombres,candidate.apellidos].filter(Boolean).join(' ').trim();const meta=normalizeUsermeta(candidate.usuarioMeta);return name||(meta?`@${meta}`:'Postulante sin nombre');}
 contactReference(channel:'LLAMADA'|'WHATSAPP'):string {const candidate=this.candidate();const meta=normalizeUsermeta(candidate.usuarioMeta);return channel==='LLAMADA'?(candidate.numeroExclusivoLlamadas||candidate.celular||'Sin número'):(candidate.celular||(meta?`@${meta}`:'Sin contacto'));}
 private hasContactValue(value:unknown):boolean {return String(value??'').trim().length>0;}
  onMeetDateInput(event:Event):void {
   const input=event.target as HTMLInputElement;
   const digits=input.value.replace(/\D/g,'').slice(0,8);
   const display=digits.length>4?`${digits.slice(0,2)}/${digits.slice(2,4)}/${digits.slice(4)}`:digits.length>2?`${digits.slice(0,2)}/${digits.slice(2)}`:digits;
   if(input.value!==display)input.value=display;
   this.form.controls.fechaMeetText.setValue(display,{emitEvent:false});
   this.form.controls.fechaMeet.setValue(this.parseMeetDate(display)??'',{emitEvent:false});
   this.error.set('');this.invalidField.set('');
  }
  onMeetDateBlur():void {
   const value=this.form.controls.fechaMeetText.value;
   if(value&&!this.parseMeetDate(value)){this.invalidField.set('fechaMeetText');this.error.set('Indica una fecha válida en formato dd/mm/aaaa.');}
  }
  openMeetDatePicker(input:HTMLInputElement):void {input.showPicker?.();}
  setMeetDateFromPicker(event:Event):void {
   const value=(event.target as HTMLInputElement).value;
   if(!value)return;
   const [year,month,day]=value.split('-');
   const display=`${day}/${month}/${year}`;
   this.form.controls.fechaMeetText.setValue(display);
   this.form.controls.fechaMeet.setValue(value);
   this.error.set('');this.invalidField.set('');
  }
  private parseMeetDate(value:string|null|undefined):string|null {
   const match=/^(\d{2})\/(\d{2})\/(\d{4})$/.exec(String(value??'').trim());
   if(!match)return null;
   const day=Number(match[1]);const month=Number(match[2]);const year=Number(match[3]);
   const date=new Date(year,month-1,day);
   if(date.getFullYear()!==year||date.getMonth()!==month-1||date.getDate()!==day)return null;
   return `${year}-${String(month).padStart(2,'0')}-${String(day).padStart(2,'0')}`;
  }
 title(a:GestionAccion|null):string {
  const labels:Record<GestionAccion,string>={NO_CONTACTO:'Intento sin contacto',SEGUIMIENTO:'Guardar seguimiento',AGENDAR:'Programar actividad',AGENDAR_MEET:'Asignar Meet',REPROGRAMAR:'Reprogramar actividad',REPROGRAMAR_MEET:'Reprogramar Meet',ASISTIO_MEET:'Registrar asistencia',INASISTENCIA:'Registrar inasistencia',CANCELAR_CITA:'Cancelar actividad',EVALUAR:'Registrar evaluación',NO_INTERESADO:'Cerrar postulación',RECHAZAR:'Rechazar postulación',APROBAR:'Aprobar postulación',ASIGNAR_GRUPO:'Asignar grupo'};
  return a?labels[a]:'Selecciona una gestión';
 }
 eventLabel(value:string|null|undefined):string {
  const labels:Record<string,string>={REGISTRO_POSTULACION:'Postulación registrada',ACTUALIZACION_DATOS_POSTULANTE:'Datos actualizados',REGISTRAR_CONTACTO:'Contacto registrado',CONTACTO:'Contacto registrado',TIPIFICACION:'Tipificación',AGENDAR_MEET:'Meet programado',REPROGRAMAR_MEET:'Meet reprogramado',ASISTIO_MEET:'Asistencia al Meet',INASISTENCIA:'Inasistencia al Meet',EVALUAR:'Evaluación del Meet',APROBACION_RECLUTAMIENTO:'Postulación aprobada',RECHAZO_RECLUTAMIENTO:'Postulación rechazada',BAJA_POSTULACION:'Postulación dada de baja'};
  return !value?'Evento registrado':labels[value]??this.label(value);
 }
 historyTitle(event:EventoResponse):string {
  const detail=event.subtipificacion||event.tipificacion;
  return event.accion==='TIPIFICACION'&&detail?`${this.eventLabel(event.accion)} · ${this.label(detail)}`:this.eventLabel(event.accion);
 }
 historyMeta(event:EventoResponse):string {
  return [event.modalidadContacto?this.label(event.modalidadContacto):null,event.etapa?this.label(event.etapa):null,this.responsibleLabel(event.idEmpleadoResponsable)].filter(Boolean).join(' · ');
 }
 historyDetail(event:EventoResponse):string {
  if(event.accion==='BAJA_POSTULACION'&&(event.motivoBaja||event.estadoBandejaAnterior)){
   const motivo=event.motivoBaja?`Motivo: ${this.label(event.motivoBaja)}`:null;
   const estado=event.estadoBandejaAnterior?`Estado anterior: ${this.label(event.estadoBandejaAnterior)}`:null;
   return [motivo,estado,event.observacion].filter(Boolean).join(' · ')||'Sin detalle adicional';
  }
  return event.observacion||'Sin detalle adicional';
 }
 activityResponsible(id:number|null|undefined):string {
  return this.responsibleLabel(id);
 }
 private responsibleLabel(id:number|null|undefined):string {
  const employee=id?this.responsibleEmployees()[id]:undefined;
  if(!employee)return 'Responsable no disponible';
  const words=(employee.nombreCompleto??'').trim().split(/\s+/).filter(Boolean);
  const name=words.length>=3?[words[0],words[2]].join(' '):words.slice(0,2).join(' ')||'Responsable';
  const role=this.label(employee.rolPrincipal||employee.roles?.[0]||'RESPONSABLE');
  return `${name} · ${role}`;
 }
 activityIcon(activity:{tipo?:string|null;estado?:string|null}):string {
  const status=(activity.estado||'').toUpperCase();
  if(status.includes('CANCEL'))return 'ti-calendar-off';
  if(status.includes('REALIZ')||status.includes('COMPLET'))return 'ti-calendar-check';
  if(status.includes('INASIST'))return 'ti-calendar-x';
  return 'ti-calendar-event';
 }
 activityTone(activity:{tipo?:string|null;estado?:string|null}):string {
  const status=(activity.estado||'').toUpperCase();
  if(status.includes('CANCEL')||status.includes('INASIST'))return 'danger';
  if(status.includes('REALIZ')||status.includes('COMPLET'))return 'success';
  return 'accent';
 }
 historyIcon(event:EventoResponse):string {
  const action=(event.accion||'').toUpperCase();
  if(action.includes('APROB'))return 'ti-circle-check';
  if(action.includes('RECHAZ')||action.includes('BAJA')||action.includes('NO_INTERES'))return 'ti-circle-x';
  if(action.includes('INASIST'))return 'ti-user-off';
  if(action.includes('ASIST')||action.includes('EVALU'))return 'ti-user-check';
  if(action.includes('MEET')||action.includes('AGENDAR')||action.includes('REPROGRAM'))return 'ti-calendar-event';
  if(event.modalidadContacto==='WHATSAPP')return 'ti-brand-whatsapp';
  if(event.modalidadContacto==='LLAMADA')return 'ti-phone';
  if(action.includes('ACTUALIZACION'))return 'ti-pencil';
  return 'ti-history';
 }
 historyTone(event:EventoResponse):string {
  const action=(event.accion||'').toUpperCase();
  if(action.includes('APROB'))return 'success';
  if(action.includes('RECHAZ')||action.includes('BAJA')||action.includes('NO_INTERES'))return 'danger';
  if(action.includes('INASIST'))return 'warning';
  if(action.includes('MEET')||action.includes('AGENDAR')||action.includes('REPROGRAM'))return 'accent';
  return 'neutral';
 }
 label(s:string|null|undefined):string {
  const labels:Record<string,string>={RECLUTAMIENTO:'Postulación',POSTULANTE:'Por contactar',EN_GESTION:'En gestión',SIN_CONTACTO:'Sin contacto',NO_INTERESADO:'No interesado',EN_PROCESO:'En proceso',WHATSAPP:'WhatsApp',MEET:'Meet',APTO_PARA_CAPACITACION:'Apto para capacitación',RECLUTADOR:'Reclutador',SUPERVISOR_RECLUTAMIENTO:'Supervisor de Reclutamiento',CAPACITADOR:'Capacitador',RRHH:'RRHH'};
  return !s?'Sin registrar':labels[s]??s.toLowerCase().replace(/_/g,' ').replace(/^./,x=>x.toUpperCase());
 }
 documentTypeLabel(value:string|null|undefined):string {
  return value==='DNI'?'DNI':value==='CE'?'CE':value==='PASAPORTE'?'Pasaporte':'Pendiente';
 }
 reasonLabel():string {
  const value=this.form.controls.motivo.value;
  return value?this.label(value):'Seleccionar motivo';
 }
 selectReason(value:string,menu:HTMLDetailsElement):void {
  this.form.controls.motivo.setValue(value);
  this.form.controls.motivo.markAsDirty();
  this.form.markAsDirty();
  menu.open=false;
 }
 meetSlotLabel():string {
  const value=Number(this.form.controls.idHorarioMeet.value);
  return this.meetSlots().find(slot=>slot.id===value)?.etiqueta??'Seleccionar horario';
 }
 meetSlotSelected(value:number):boolean {return Number(this.form.controls.idHorarioMeet.value)===value;}
 selectMeetSlot(value:number,menu:HTMLDetailsElement):void {
  this.form.controls.idHorarioMeet.setValue(value);
  this.form.controls.idHorarioMeet.markAsDirty();
  this.form.markAsDirty();
  this.error.set('');this.invalidField.set('');
  menu.open=false;
 }
 turnoLabel():string {
  const labels:Record<string,string>={MORNING:'Mañana',AFTERNOON:'Tarde',NIGHT:'Noche'};
  return labels[this.postulationForm.controls.horario.value]??'Seleccionar turno';
 }
 modalidadLabel():string {
  const labels:Record<string,string>={FULL_TIME:'Tiempo completo',PART_TIME:'Medio tiempo',SEMI_FULL:'Semi full',SUPER_FULL:'Super full'};
  return labels[this.postulationForm.controls.modalidad.value]??'Seleccionar modalidad';
 }
 operationalSelected(control:'horario'|'modalidad',value:string):boolean {
  return this.postulationForm.controls[control].value===value;
 }
 selectHorario(value:string,menu:HTMLDetailsElement):void {
  this.postulationForm.controls.horario.setValue(value);this.postulationForm.controls.horario.markAsDirty();this.postulationForm.markAsDirty();this.dataError.set('');menu.open=false;
 }
 selectTipoDocumento(value:string,menu:HTMLDetailsElement):void {
  this.datosForm.controls.tipoDocumento.setValue(value);this.datosForm.controls.tipoDocumento.markAsDirty();this.datosForm.markAsDirty();this.dataError.set('');menu.open=false;
 }
 selectModalidad(value:string,menu:HTMLDetailsElement):void {
  this.postulationForm.controls.modalidad.setValue(value);this.postulationForm.controls.modalidad.markAsDirty();this.postulationForm.markAsDirty();this.dataError.set('');menu.open=false;
 }
 date(value:string|null|undefined):string {
  if(!value)return 'Sin registrar';
  return new Date(value.length===10?value+'T12:00:00':value).toLocaleString('es-PE',{day:'2-digit',month:'short',hour:'2-digit',minute:'2-digit'});
 }
 appointmentDate(value:string|null|undefined):string {
  const d=this.parseDate(value);
  if(!d)return 'Sin fecha';
  const months=['ENE','FEB','MAR','ABR','MAY','JUN','JUL','AGO','SEP','OCT','NOV','DIC'];
  return `${String(d.getDate()).padStart(2,'0')} ${months[d.getMonth()]}`;
 }
 appointmentTime(value:string|null|undefined):string {
  const d=this.parseDate(value);
  return d?new Intl.DateTimeFormat('en-US',{hour:'2-digit',minute:'2-digit',hour12:true}).format(d):'Sin hora';
 }
 private parseDate(value:string|null|undefined):Date|null {
  if(!value)return null;
  const d=new Date(value.length===10?value+'T12:00:00':value);
  return Number.isNaN(d.getTime())?null:d;
 }
 overdue():boolean {return !!this.pending()&&new Date(this.pending()!.fechaHora).getTime()<Date.now();}
 now():string {const d=new Date();const z=(n:number)=>String(n).padStart(2,'0');return d.getFullYear()+'-'+z(d.getMonth()+1)+'-'+z(d.getDate())+'T'+z(d.getHours())+':'+z(d.getMinutes());}
 nowWithSeconds():string {const d=new Date();const z=(n:number)=>String(n).padStart(2,'0');return d.getFullYear()+'-'+z(d.getMonth()+1)+'-'+z(d.getDate())+'T'+z(d.getHours())+':'+z(d.getMinutes())+':'+z(d.getSeconds());}
 errorText(e:HttpErrorResponse):string {return e.error?.message??'No se pudo completar la operación. Conservamos tus datos; vuelve a intentarlo.';}
}
