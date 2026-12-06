export interface PendingCall {
  caller?: string;
  callerName?: string;
  callee?: string;
  type?: string;
}

export interface RedspaceCallsPlugin {
  /** Para o toque nativo, cancela a notificação de chamada e limpa a chamada pendente. */
  dismissCall(): Promise<void>;
  /** Lê a chamada pendente guardada pelo serviço nativo (ou objeto vazio). */
  getPendingCall(): Promise<PendingCall>;
  /** Guarda a URL base da API para o Recusar nativo (POST /api/calls/reject). */
  setApiBaseUrl(options: { url: string }): Promise<void>;
}

declare const RedspaceCalls: RedspaceCallsPlugin;
export default RedspaceCalls;
