import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ReactiveFormsModule, FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { MatDialogModule } from '@angular/material/dialog';
import { DragDropModule } from '@angular/cdk/drag-drop';

import { ListaEmpresasComponent } from './lista-empresas.component';
import { NuevaEmpresaComponent } from './nueva-empresa.component';
import { EditarEmpresaComponent } from './editar-empresa.component';
import { DetalleEmpresaComponent } from './detalle-empresa.component';
import { DetalleEmpresaAdminComponent } from './detalle-empresa-admin.component';
import { CredentialTemplateEditorComponent } from './credential-template-editor.component';
import { DashboardEmpresasComponent } from './dashboard-empresas.component';
import { UserModalComponent } from './user-modal/user-modal.component';
import { EmpresasRoutingModule } from './empresas-routing.module';
import { SharedModule } from '../../../../shared/shared.module';
import { BirthdayGreetingCardComponent } from '../../../../shared/birthday-greeting/birthday-greeting-card.component';
import { ApprovalsListComponent } from './approvals-list.component';
import { MatrixConfigComponent } from './matrix-config.component';
import { DiagnosticoBdComponent } from './diagnostico-bd.component';
import { ModulosEmpresaComponent } from './modulos-empresa.component';
import { SuscripcionesEmpresaComponent } from './suscripciones-empresa.component';
import { EmpleadosEmpresaComponent } from './empleados-empresa.component';
import { AulaVirtualAdminComponent } from './aula-virtual/aula-virtual-admin.component';

@NgModule({
  declarations: [
    ListaEmpresasComponent,
    NuevaEmpresaComponent,
    EditarEmpresaComponent,
    DetalleEmpresaComponent,
    DetalleEmpresaAdminComponent,
    CredentialTemplateEditorComponent,
    DashboardEmpresasComponent,
    UserModalComponent,
    ApprovalsListComponent,
    MatrixConfigComponent,
    DiagnosticoBdComponent,
    ModulosEmpresaComponent,
    SuscripcionesEmpresaComponent,
    EmpleadosEmpresaComponent,
    AulaVirtualAdminComponent
  ],
  imports: [
    CommonModule,
    ReactiveFormsModule,
    FormsModule,
    RouterModule,
    EmpresasRoutingModule,
    SharedModule,
    BirthdayGreetingCardComponent,
    MatDialogModule,
    DragDropModule
  ]
})
export class EmpresasModule { }
