# redspace-calls

Plugin Capacitor local do Redspace: tela de chamada de verdade (estilo
WhatsApp) no Android.

## O que faz

- `CallMessagingService` estende o `MessagingService` do
  @capacitor/push-notifications e intercepta mensagens FCM só-dados de
  chamada ao vivo (prioridade maior no intent-filter). Mensagens que não são
  chamada seguem o fluxo normal do plugin de push.
- `CallRingService` (foreground service) toca o toque de chamada do próprio
  aparelho em loop (MediaPlayer + `RingtoneManager.TYPE_RINGTONE`) e mantém
  a notificação de chamada com full-screen intent, botões Atender/Recusar e
  categoria `CATEGORY_CALL`. Para sozinho após 30s (TTL da oferta).
- `CallLauncherActivity` (transparente, `showWhenLocked` + `turnScreenOn`)
  abre o app quando a chamada chega com a tela bloqueada.
- `CallActionReceiver`: Atender abre o app (a oferta é reenviada pelo
  servidor ao conectar); Recusar faz POST `/api/calls/reject`.
- `RedspaceCallsPlugin` (JS): `dismissCall()`, `getPendingCall()` e
  `setApiBaseUrl()` — o app chama via
  `window.Capacitor.registerPlugin('RedspaceCalls')`.

## Por que o canal é outro

O canal `redspace_calls` (criado pelo JS) tem som `ringtone.wav` e é
imutável. A notificação nativa usa o canal `redspace_calls_fullscreen`,
criado SEM som pelo serviço — o toque vem do MediaPlayer. Se usasse o
canal antigo, o sistema tocaria `ringtone.wav` junto com o toque do
aparelho.

## Servidor

O push de chamada ao vivo é só-dados (sem `notification`): com payload
`notification` o Firebase exibiria uma notificação comum e o serviço
nativo nunca veria a mensagem. Chamada perdida continua com
`notification` (vira notificação comum).
