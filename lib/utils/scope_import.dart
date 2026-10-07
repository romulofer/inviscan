import 'scope_matcher.dart';

/// Resultado da leitura de uma lista de escopo.
class ScopeImportResult {
  const ScopeImportResult({required this.valid, required this.invalid});

  /// Entradas válidas, sem repetição, na ordem em que apareceram.
  final List<String> valid;

  /// Entradas ignoradas por não serem padrões de escopo válidos.
  final List<String> invalid;
}

const _csvColumnNames = {'identifier', 'asset', 'target', 'scope', 'domain'};

/// Lê uma lista de escopo colada ou vinda de arquivo (`.txt` ou `.csv`).
///
/// Uma entrada por linha. Em CSV usa a coluna `identifier`, `asset`, `target`,
/// `scope` ou `domain` (a primeira que existir); sem cabeçalho reconhecido usa
/// a primeira coluna. Ignora linhas vazias e as iniciadas por `#`.
ScopeImportResult parseScopeText(String text) {
  final lines =
      text
          .split(RegExp(r'\r\n|\r|\n'))
          .map((l) => l.trim())
          .where((l) => l.isNotEmpty && !l.startsWith('#'))
          .toList();

  var column = 0;
  var skipFirst = false;
  if (lines.isNotEmpty && lines.first.contains(',')) {
    final header = _splitCsv(lines.first).map((c) => c.toLowerCase()).toList();
    final idx = header.indexWhere(_csvColumnNames.contains);
    if (idx >= 0) {
      column = idx;
      skipFirst = true;
    }
  }

  final valid = <String>[];
  final invalid = <String>[];
  final seen = <String>{};
  for (var i = skipFirst ? 1 : 0; i < lines.length; i++) {
    final line = lines[i];
    final cell = line.contains(',') ? _cell(_splitCsv(line), column) : line;
    final entry = cell.trim();
    if (entry.isEmpty) continue;
    if (!isValidScopePattern(entry)) {
      invalid.add(entry);
      continue;
    }
    final normalized = entry.toLowerCase();
    if (seen.add(normalized)) valid.add(normalized);
  }
  return ScopeImportResult(valid: valid, invalid: invalid);
}

String _cell(List<String> cells, int index) =>
    index < cells.length ? cells[index] : '';

/// Separa uma linha CSV respeitando aspas duplas.
List<String> _splitCsv(String line) {
  final out = <String>[];
  final cur = StringBuffer();
  var inQuotes = false;
  for (var i = 0; i < line.length; i++) {
    final ch = line[i];
    if (ch == '"') {
      if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
        cur.write('"');
        i++;
      } else {
        inQuotes = !inQuotes;
      }
    } else if (ch == ',' && !inQuotes) {
      out.add(cur.toString());
      cur.clear();
    } else {
      cur.write(ch);
    }
  }
  out.add(cur.toString());
  return out;
}
