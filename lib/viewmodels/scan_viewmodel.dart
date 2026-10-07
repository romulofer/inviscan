import 'package:flutter/foundation.dart';

import '../l10n/app_localizations.dart';
import '../models/program_profile.dart';
import '../models/scan_preset.dart';
import '../services/scan_service.dart';

class ScanViewModel extends ChangeNotifier {
  final ScanService _scanService = ScanService();

  List<String> subdomains = [];
  List<String> activeSubdomains = [];
  List<String> logs = [];

  bool isLoading = false;
  bool isRunningHttprobe = false;
  double? httprobeProgress;

  Future<void> scan(
    String domain,
    AppLocalizations l10n, {
    ScanPreset preset = ScanPreset.defaultPreset,
    ProgramProfile? profile,
  }) async {
    // Impede scans concorrentes: o ViewModel é compartilhado pelo app e um
    // segundo scan corromperia o estado e dispararia processos em paralelo.
    if (isLoading) return;
    isLoading = true;
    logs = [];
    subdomains = [];
    activeSubdomains = [];
    isRunningHttprobe = false;
    httprobeProgress = null;
    notifyListeners();

    final List<String> logsLocal = [];

    void handleLog(String log) {
      logsLocal.add(log);
      logs = List.from(logsLocal);
      notifyListeners();
    }

    void handleHttprobeProgress(int current, int total) {
      httprobeProgress = total == 0 ? 0.0 : current / total;
      notifyListeners();
    }

    void handleHttprobeStart() {
      isRunningHttprobe = true;
      notifyListeners();
    }

    void handleHttprobeEnd() {
      isRunningHttprobe = false;
      httprobeProgress = null;
      notifyListeners();
    }

    try {
      final (all, activeList) = await _scanService.scanDomainWithProgress(
        domain,
        l10n,
        preset: preset,
        profile: profile,
        onLog: handleLog,
        onHttprobeStart: handleHttprobeStart,
        onHttprobeProgress: handleHttprobeProgress,
        onHttprobeEnd: handleHttprobeEnd,
      );

      subdomains = all.toList();
      subdomains.sort();
      activeSubdomains = activeList;
    } catch (e) {
      handleLog(l10n.errorGeneric(e));
    }

    isLoading = false;
    notifyListeners();
  }
}
