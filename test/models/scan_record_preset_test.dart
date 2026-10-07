import 'package:flutter_test/flutter_test.dart';
import 'package:inviscan/models/scan_record.dart';

void main() {
  final start = DateTime(2025, 6, 1, 12);

  test('preset é serializado e restaurado', () {
    final r = ScanRecord(
      id: 'a',
      domain: 'example.com',
      startedAt: start,
      subdomainsFound: 1,
      status: 'success',
      preset: 'quick',
    );
    expect(r.toMap()['preset'], 'quick');
    expect(ScanRecord.fromMap(r.toMap()).preset, 'quick');
  });

  test('registro antigo sem preset continua abrindo', () {
    final antigo = {
      'id': 'a',
      'domain': 'example.com',
      'startedAt': start.toIso8601String(),
      'finishedAt': null,
      'subdomainsFound': 3,
      'status': 'success',
      'outputDir': '/tmp/x',
    };
    final r = ScanRecord.fromMap(antigo);
    expect(r.preset, isNull);
    expect(r.subdomainsFound, 3);
  });
}
