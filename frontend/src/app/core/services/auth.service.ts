import { HttpClient } from '@angular/common/http';
import { Injectable, computed, signal } from '@angular/core';
import { Observable, map, tap } from 'rxjs';

import { API_BASE_URL } from '../config/api.config';
import { LoginRequest, TokenResponse } from '../models/dto';
import { Role } from '../models/enums';

interface JwtPayload {
  sub: string;
  role: string;
  iat: number;
  exp: number;
}

interface SessaoUsuario {
  email: string;
  role: Role;
  expiraEm: number;
}

const STORAGE_KEY = 'tcc_auth_token';
const STORAGE_KEY_TROCA_SENHA = 'tcc_troca_senha';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly sessao = signal<SessaoUsuario | null>(this.carregarSessaoInicial());
  private readonly trocaSenhaPendente = signal(this.carregarTrocaSenhaInicial());

  /**
   * Senha provisória ainda não trocada. Vem do login e fica guardada para o F5; o back-end continua sendo a
   * fonte da verdade e devolve 403 com código próprio se a flag local se perder.
   */
  readonly trocaSenhaObrigatoria = this.trocaSenhaPendente.asReadonly();

  readonly usuarioAtual = computed(() => this.sessao());
  readonly role = computed(() => this.sessao()?.role ?? null);
  readonly autenticado = computed(() => {
    const atual = this.sessao();
    return atual !== null && atual.expiraEm > Date.now();
  });

  constructor(private readonly http: HttpClient) {}

  loginAluno(request: LoginRequest): Observable<TokenResponse> {
    return this.autenticarComRoleEsperada(request, Role.ROLE_ALUNO);
  }

  loginCoordenador(request: LoginRequest): Observable<TokenResponse> {
    return this.autenticarComRoleEsperada(request, Role.ROLE_COORDENADOR);
  }

  logout(): void {
    localStorage.removeItem(STORAGE_KEY);
    localStorage.removeItem(STORAGE_KEY_TROCA_SENHA);
    this.sessao.set(null);
    this.trocaSenhaPendente.set(false);
  }

  exigirTrocaSenha(): void {
    localStorage.setItem(STORAGE_KEY_TROCA_SENHA, 'true');
    this.trocaSenhaPendente.set(true);
  }

  concluirTrocaSenha(): void {
    localStorage.removeItem(STORAGE_KEY_TROCA_SENHA);
    this.trocaSenhaPendente.set(false);
  }

  getToken(): string | null {
    return localStorage.getItem(STORAGE_KEY);
  }

  private autenticarComRoleEsperada(request: LoginRequest, roleEsperada: Role): Observable<TokenResponse> {
    return this.http.post<TokenResponse>(`${API_BASE_URL}/auth/login`, request).pipe(
      map((resposta) => {
        const payload = this.decodificarToken(resposta.accessToken);
        if (!payload || payload.role !== roleEsperada) {
          throw new Error('ACESSO_NAO_AUTORIZADO');
        }
        return resposta;
      }),
      tap((resposta) => this.atualizarSessao(resposta)),
    );
  }

  /** Usado também após a troca da própria senha, que invalida o token em uso e devolve um novo. */
  atualizarSessao(resposta: TokenResponse): void {
    const payload = this.decodificarToken(resposta.accessToken);
    if (!payload) {
      return;
    }
    localStorage.setItem(STORAGE_KEY, resposta.accessToken);
    this.sessao.set({ email: payload.sub, role: payload.role as Role, expiraEm: payload.exp * 1000 });
    if (resposta.trocaSenhaObrigatoria) {
      this.exigirTrocaSenha();
    } else {
      this.concluirTrocaSenha();
    }
  }

  private carregarTrocaSenhaInicial(): boolean {
    return this.sessao() !== null && localStorage.getItem(STORAGE_KEY_TROCA_SENHA) === 'true';
  }

  private carregarSessaoInicial(): SessaoUsuario | null {
    const token = localStorage.getItem(STORAGE_KEY);
    if (!token) {
      return null;
    }
    const payload = this.decodificarToken(token);
    if (!payload) {
      localStorage.removeItem(STORAGE_KEY);
      return null;
    }
    return { email: payload.sub, role: payload.role as Role, expiraEm: payload.exp * 1000 };
  }

  private decodificarToken(token: string): JwtPayload | null {
    try {
      const [, payloadBase64] = token.split('.');
      const normalizado = payloadBase64.replace(/-/g, '+').replace(/_/g, '/');
      const json = decodeURIComponent(
        atob(normalizado)
          .split('')
          .map((c) => '%' + c.charCodeAt(0).toString(16).padStart(2, '0'))
          .join(''),
      );
      return JSON.parse(json) as JwtPayload;
    } catch {
      return null;
    }
  }
}
