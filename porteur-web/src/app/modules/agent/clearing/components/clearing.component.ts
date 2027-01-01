import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';

import { AgentApi, ClearingFile } from '../../../../core/agent-api';
import { DhPipe } from '../../../../core/money';
import { errorMessage } from '../../../../core/problem';

const GAPS: Record<ClearingFile['gaps'][number]['type'], string> = {
  ABSENTE_EMETTEUR: 'Dans le fichier, mais inconnue de la banque',
  ABSENTE_SWITCH: 'Connue de la banque, mais absente du fichier',
  MONTANT_DIFFERENT: 'Les deux montants sont différents',
  STATUT_DIFFERENT: 'Dans le fichier, mais jamais débitée chez nous',
};
const STATUSES: Record<ClearingFile['status'], string> = {
  A_IMPORTER: 'Import en cours',
  IMPORTE: 'Importé',
  REJETE: 'Refusé en entier',
};

/** Rapprochement : le fichier du switch et les opérations de la banque disent-ils la même chose ? */
@Component({
  selector: 'app-clearing',
  imports: [DatePipe, DhPipe, ReactiveFormsModule],
  templateUrl: './clearing.component.html',
})
export class ClearingPage {
  private readonly api = inject(AgentApi);

  protected readonly files = signal<ClearingFile[]>([]);
  protected readonly loaded = signal(false);
  protected readonly message = signal('');
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected readonly form = new FormGroup({
    date: new FormControl(new Date().toISOString().slice(0, 10), {
      nonNullable: true,
      validators: Validators.required,
    }),
  });

  constructor() {
    void this.load();
  }

  protected load(): Promise<void> {
    return this.run(() => Promise.resolve());
  }

  protected search(): Promise<void> {
    return this.run(async () => {
      const { newFiles } = await this.api.searchClearingFiles(this.form.getRawValue().date);
      this.message.set(
        newFiles ? 'Fichier trouvé. Il est en cours d’import, actualisez dans un instant.' : 'Aucun nouveau fichier pour cette journée.',
      );
    });
  }

  protected compare(file: ClearingFile): Promise<void> {
    return this.run(() => this.api.compareClearingFile(file.fileId));
  }

  protected clean(file: ClearingFile): boolean {
    return file.status === 'IMPORTE' && file.gaps.length === 0;
  }

  protected status(file: ClearingFile): string {
    return STATUSES[file.status];
  }

  protected gapText(type: ClearingFile['gaps'][number]['type']): string {
    return GAPS[type];
  }

  private async run(action: () => Promise<unknown>): Promise<void> {
    this.busy.set(true);
    this.message.set('');
    this.error.set('');
    try {
      await action();
      this.files.set(await this.api.clearingFiles());
      this.loaded.set(true);
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }
}
