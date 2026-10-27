import { HttpErrorResponse } from '@angular/common/http';
import {
  Component,
  ElementRef,
  EventEmitter,
  HostListener,
  OnDestroy,
  OnInit,
  Output,
  ViewChild,
  computed,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { AlunoCadastradoResponse, CursoResponse } from '../../../core/models/dto';
import { ProblemDetail } from '../../../core/models/problem-detail';
import { AlunosCoordenacaoService } from '../../../core/services/alunos-coordenacao.service';
import { CursoService } from '../../../core/services/curso.service';

export const TAMANHO_MAXIMO_NOME = 150;
export const TAMANHO_MAXIMO_EMAIL = 180;
export const TAMANHO_MAXIMO_MATRICULA = 30;

type CampoCadastro = 'nome' | 'email' | 'matricula' | 'cursoId';
type ErrosCadastro = Partial<Record<CampoCadastro, string>>;

const CAMPOS: readonly CampoCadastro[] = ['nome', 'email', 'matricula', 'cursoId'];
const PADRAO_EMAIL = /^[^\s@]+@[^\s@]+$/;
const PADRAO_MATRICULA = /^[A-Za-z0-9./-]+$/;
const MENSAGEM_ERRO_GENERICA = 'Não foi possível cadastrar o aluno. Tente novamente.';
const CLASSE_CAMPO = 'w-full rounded-lg border px-3 py-2 text-sm focus:outline-none focus:ring-1';
const CLASSE_CAMPO_VALIDO = `${CLASSE_CAMPO} border-slate-300 focus:border-blue-500 focus:ring-blue-500`;
const CLASSE_CAMPO_INVALIDO = `${CLASSE_CAMPO} border-red-400 focus:border-red-500 focus:ring-red-500`;

/**
 * Cadastro em dois passos: formulário e senha provisória. A senha só existe neste componente e é exibida uma
 * única vez; por isso o modal não fecha por Esc nem por clique no fundo, só pelos botões.
 */
@Component({
  selector: 'app-cadastro-aluno-modal',
  standalone: true,
  imports: [FormsModule, RouterLink],
  template: `
    <div class="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/40 p-4">
      <div
        #dialogo
        role="dialog"
        aria-modal="true"
        aria-labelledby="cadastro-aluno-titulo"
        tabindex="-1"
        class="max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-2xl bg-white p-6 shadow-xl outline-none"
      >
        @if (alunoCadastrado(); as aluno) {
          <h2 id="cadastro-aluno-titulo" class="mb-1 text-base font-semibold text-slate-800">Aluno cadastrado</h2>
          <p class="mb-4 text-sm text-slate-600">
            {{ aluno.nome }} ({{ aluno.email }}) já pode entrar com a senha provisória abaixo.
          </p>

          <label class="mb-1 block text-sm font-medium text-slate-700" for="senha-provisoria">Senha provisória</label>
          <div class="flex gap-2">
            <input
              #campoSenha
              id="senha-provisoria"
              data-testid="senha-provisoria"
              type="text"
              readonly
              autocomplete="off"
              spellcheck="false"
              class="w-full rounded-lg border border-slate-300 bg-slate-50 px-3 py-2 font-mono text-base tracking-wider text-slate-800"
              [value]="aluno.senhaProvisoria"
              (focus)="campoSenha.select()"
            />
            <button
              #botaoCopiar
              type="button"
              data-testid="copiar-senha"
              class="whitespace-nowrap rounded-lg border border-blue-600 px-3 py-2 text-sm font-medium text-blue-600 hover:bg-blue-50"
              (click)="copiarSenha(campoSenha)"
            >
              {{ copiada() ? 'Copiada!' : 'Copiar' }}
            </button>
          </div>
          @if (falhaAoCopiar()) {
            <p data-testid="falha-copiar" role="alert" class="mt-1 text-xs text-red-600">
              Não foi possível copiar automaticamente. A senha está selecionada: copie com Ctrl+C.
            </p>
          }

          <p data-testid="aviso-senha" class="mt-4 rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800">
            <strong>Esta senha não será exibida novamente.</strong> Copie e repasse ao aluno antes de fechar.
            Ele poderá trocá-la em Ajustes depois de entrar.
          </p>

          <div class="mt-6 flex justify-end">
            <button
              type="button"
              data-testid="fechar-senha"
              class="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700"
              (click)="concluir()"
            >
              Fechar
            </button>
          </div>
        } @else {
          <h2 id="cadastro-aluno-titulo" class="mb-4 text-base font-semibold text-slate-800">Novo aluno</h2>

          <form (ngSubmit)="salvar()" class="flex flex-col gap-4" novalidate>
            <div>
              <label class="mb-1 block text-sm font-medium text-slate-700" for="cadastro-nome">Nome</label>
              <input
                id="cadastro-nome"
                name="nome"
                data-testid="campo-nome"
                autocomplete="off"
                [maxlength]="tamanhoMaximoNome"
                [(ngModel)]="nome"
                [attr.aria-invalid]="!!erros().nome"
                [attr.aria-describedby]="erros().nome ? 'erro-cadastro-nome' : null"
                [class]="classesCampos().nome"
              />
              @if (erros().nome) {
                <p id="erro-cadastro-nome" data-testid="erro-nome" class="mt-1 text-xs text-red-600">{{ erros().nome }}</p>
              }
            </div>

            <div>
              <label class="mb-1 block text-sm font-medium text-slate-700" for="cadastro-email">E-mail</label>
              <input
                id="cadastro-email"
                name="email"
                type="email"
                data-testid="campo-email"
                autocomplete="off"
                [maxlength]="tamanhoMaximoEmail"
                [(ngModel)]="email"
                [attr.aria-invalid]="!!erros().email"
                [attr.aria-describedby]="erros().email ? 'erro-cadastro-email' : null"
                [class]="classesCampos().email"
              />
              @if (erros().email) {
                <p id="erro-cadastro-email" data-testid="erro-email" class="mt-1 text-xs text-red-600">{{ erros().email }}</p>
              }
            </div>

            <div>
              <label class="mb-1 block text-sm font-medium text-slate-700" for="cadastro-matricula">Matrícula</label>
              <input
                id="cadastro-matricula"
                name="matricula"
                data-testid="campo-matricula"
                autocomplete="off"
                [maxlength]="tamanhoMaximoMatricula"
                [(ngModel)]="matricula"
                [attr.aria-invalid]="!!erros().matricula"
                [attr.aria-describedby]="erros().matricula ? 'erro-cadastro-matricula' : null"
                [class]="classesCampos().matricula"
              />
              @if (erros().matricula) {
                <p id="erro-cadastro-matricula" data-testid="erro-matricula" class="mt-1 text-xs text-red-600">
                  {{ erros().matricula }}
                </p>
              }
            </div>

            <div>
              <label class="mb-1 block text-sm font-medium text-slate-700" for="cadastro-curso">Curso</label>
              @if (carregandoCursos()) {
                <p class="text-sm text-slate-500">Carregando cursos...</p>
              } @else if (cursosOrdenados().length === 0) {
                <p data-testid="sem-cursos" class="text-sm text-slate-600">
                  Nenhum curso cadastrado.
                  <a routerLink="/coordenacao/cursos" class="font-medium text-blue-600 hover:underline">Cadastre um curso</a>
                  antes de cadastrar alunos.
                </p>
              } @else {
                <select
                  id="cadastro-curso"
                  name="cursoId"
                  data-testid="campo-curso"
                  [(ngModel)]="cursoId"
                  [attr.aria-invalid]="!!erros().cursoId"
                  [attr.aria-describedby]="erros().cursoId ? 'erro-cadastro-curso' : null"
                  [class]="classesCampos().cursoId"
                >
                  <option [ngValue]="null" disabled>Selecione o curso</option>
                  @for (curso of cursosOrdenados(); track curso.id) {
                    <option [ngValue]="curso.id">{{ curso.nome }}</option>
                  }
                </select>
              }
              @if (erros().cursoId) {
                <p id="erro-cadastro-curso" data-testid="erro-curso" class="mt-1 text-xs text-red-600">{{ erros().cursoId }}</p>
              }
            </div>

            <p class="text-xs text-slate-500">
              O sistema gera uma senha provisória, exibida uma única vez após o cadastro.
            </p>

            @if (erroServidor()) {
              <p data-testid="erro-servidor" role="alert" class="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">
                {{ erroServidor() }}
              </p>
            }

            <div class="mt-2 flex justify-end gap-2">
              <button
                type="button"
                data-testid="cancelar-cadastro"
                class="rounded-lg border border-slate-300 px-4 py-2 text-sm text-slate-600 hover:bg-slate-50"
                [disabled]="enviando()"
                (click)="cancelar()"
              >
                Cancelar
              </button>
              <button
                type="submit"
                data-testid="salvar-cadastro"
                class="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white transition-colors hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60"
                [disabled]="enviando() || cursosOrdenados().length === 0"
              >
                {{ enviando() ? 'Cadastrando...' : 'Cadastrar' }}
              </button>
            </div>
          </form>
        }
      </div>
    </div>
  `,
})
export class CadastroAlunoModalComponent implements OnInit, OnDestroy {
  /** Emite true quando um aluno foi cadastrado, para a listagem ser recarregada. */
  @Output() readonly fechar = new EventEmitter<boolean>();

  protected readonly tamanhoMaximoNome = TAMANHO_MAXIMO_NOME;
  protected readonly tamanhoMaximoEmail = TAMANHO_MAXIMO_EMAIL;
  protected readonly tamanhoMaximoMatricula = TAMANHO_MAXIMO_MATRICULA;

  protected nome = '';
  protected email = '';
  protected matricula = '';
  protected cursoId: number | null = null;

  protected readonly cursos = signal<CursoResponse[]>([]);
  protected readonly carregandoCursos = signal(true);
  protected readonly cursosOrdenados = computed(() =>
    [...this.cursos()].sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR')),
  );
  protected readonly enviando = signal(false);
  protected readonly erros = signal<ErrosCadastro>({});
  protected readonly classesCampos = computed(() => {
    const erros = this.erros();
    return Object.fromEntries(
      CAMPOS.map((campo) => [campo, erros[campo] ? CLASSE_CAMPO_INVALIDO : CLASSE_CAMPO_VALIDO]),
    ) as Record<CampoCadastro, string>;
  });
  protected readonly erroServidor = signal<string | null>(null);
  protected readonly alunoCadastrado = signal<AlunoCadastradoResponse | null>(null);
  protected readonly copiada = signal(false);
  protected readonly falhaAoCopiar = signal(false);

  private readonly alunosService = inject(AlunosCoordenacaoService);
  private readonly cursoService = inject(CursoService);

  private elementoDialogo: HTMLElement | null = null;
  private readonly focoAnterior: HTMLElement | null =
    document.activeElement instanceof HTMLElement ? document.activeElement : null;

  @ViewChild('dialogo')
  set dialogo(ref: ElementRef<HTMLElement> | undefined) {
    this.elementoDialogo = ref?.nativeElement ?? null;
    this.elementoDialogo?.focus();
  }

  @ViewChild('botaoCopiar')
  set botaoCopiar(ref: ElementRef<HTMLButtonElement> | undefined) {
    ref?.nativeElement.focus();
  }

  ngOnInit(): void {
    this.cursoService.listar().subscribe({
      next: (cursos) => {
        this.cursos.set(cursos);
        this.carregandoCursos.set(false);
      },
      error: () => this.carregandoCursos.set(false),
    });
  }

  ngOnDestroy(): void {
    this.alunoCadastrado.set(null);
    if (this.focoAnterior?.isConnected) {
      this.focoAnterior.focus();
    }
  }

  @HostListener('document:focusin', ['$event'])
  onFocusIn(event: FocusEvent): void {
    if (this.elementoDialogo && !this.elementoDialogo.contains(event.target as Node)) {
      this.elementoDialogo.focus();
    }
  }

  salvar(): void {
    if (this.enviando()) {
      return;
    }
    this.erroServidor.set(null);
    const erros = this.validar();
    this.erros.set(erros);
    if (Object.keys(erros).length > 0) {
      return;
    }

    this.enviando.set(true);
    this.alunosService
      .cadastrar({
        nome: this.nome.trim(),
        email: this.email.trim().toLowerCase(),
        matricula: this.matricula.trim(),
        cursoId: this.cursoId as number,
      })
      .subscribe({
        next: (aluno) => {
          this.enviando.set(false);
          this.alunoCadastrado.set(aluno);
        },
        error: (erro: HttpErrorResponse) => {
          this.enviando.set(false);
          if (erro.status !== 401) {
            this.tratarErro(erro);
          }
        },
      });
  }

  cancelar(): void {
    this.fechar.emit(false);
  }

  concluir(): void {
    this.alunoCadastrado.set(null);
    this.fechar.emit(true);
  }

  async copiarSenha(campo: HTMLInputElement): Promise<void> {
    const senha = this.alunoCadastrado()?.senhaProvisoria;
    if (!senha) {
      return;
    }
    try {
      await navigator.clipboard.writeText(senha);
      this.copiada.set(true);
      this.falhaAoCopiar.set(false);
    } catch {
      this.copiada.set(false);
      this.falhaAoCopiar.set(true);
      campo.focus();
      campo.select();
    }
  }

  private validar(): ErrosCadastro {
    const erros: ErrosCadastro = {};
    const nome = this.nome.trim();
    const email = this.email.trim();
    const matricula = this.matricula.trim();

    if (!nome) {
      erros.nome = 'Informe o nome.';
    } else if (nome.length > TAMANHO_MAXIMO_NOME) {
      erros.nome = `O nome deve ter no máximo ${TAMANHO_MAXIMO_NOME} caracteres.`;
    }

    if (!email) {
      erros.email = 'Informe o e-mail.';
    } else if (!PADRAO_EMAIL.test(email)) {
      erros.email = 'E-mail inválido.';
    } else if (email.length > TAMANHO_MAXIMO_EMAIL) {
      erros.email = `O e-mail deve ter no máximo ${TAMANHO_MAXIMO_EMAIL} caracteres.`;
    }

    if (!matricula) {
      erros.matricula = 'Informe a matrícula.';
    } else if (matricula.length > TAMANHO_MAXIMO_MATRICULA) {
      erros.matricula = `A matrícula deve ter no máximo ${TAMANHO_MAXIMO_MATRICULA} caracteres.`;
    } else if (!PADRAO_MATRICULA.test(matricula)) {
      erros.matricula = 'Use apenas letras, números, ponto, hífen ou barra.';
    }

    if (this.cursoId === null) {
      erros.cursoId = 'Selecione o curso.';
    }

    return erros;
  }

  private tratarErro(erro: HttpErrorResponse): void {
    const problem = erro.error as ProblemDetail | null;
    const errosDosCampos: ErrosCadastro = {};
    for (const campo of CAMPOS) {
      const mensagem = problem?.errors?.[campo];
      if (mensagem) {
        errosDosCampos[campo] = mensagem;
      }
    }

    if ((erro.status === 400 || erro.status === 422) && Object.keys(errosDosCampos).length > 0) {
      this.erros.set(errosDosCampos);
    } else if (erro.status === 422 && problem?.detail) {
      this.erroServidor.set(problem.detail);
    } else {
      this.erroServidor.set(MENSAGEM_ERRO_GENERICA);
    }
  }
}
