/// Limita a taxa de operações por segundo espaçando-as no tempo.
///
/// Cada chamada a [acquire] reserva o próximo horário livre e espera até ele.
/// Como o Dart é single-thread, a reserva é atômica sem travas.
class RateLimiter {
  RateLimiter({
    required int perSecond,
    DateTime Function()? now,
    Future<void> Function(Duration)? delay,
  }) : assert(perSecond > 0),
       _interval = Duration(microseconds: 1000000 ~/ perSecond),
       _now = now ?? DateTime.now,
       _delay = delay ?? Future<void>.delayed;

  final Duration _interval;
  final DateTime Function() _now;
  final Future<void> Function(Duration) _delay;
  DateTime? _next;

  Future<void> acquire() async {
    final now = _now();
    final slot = (_next == null || _next!.isBefore(now)) ? now : _next!;
    _next = slot.add(_interval);
    final wait = slot.difference(now);
    if (wait > Duration.zero) await _delay(wait);
  }
}
