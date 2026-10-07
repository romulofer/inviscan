import 'dart:io';

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import 'l10n/app_localizations.dart';
import 'providers/locale_provider.dart';
import 'providers/profile_provider.dart';
import 'providers/theme_provider.dart';
import 'screens/home_screen.dart';
import 'services/tool_installer.dart';
import 'utils/android_native.dart';
import 'utils/binaries.dart';
import 'viewmodels/scan_viewmodel.dart';

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  // Android: ferramentas vêm empacotadas no APK; resolve pelo nativeLibraryDir.
  if (Platform.isAndroid) {
    setAndroidNativeLibDir(await fetchAndroidNativeLibDir());
  }
  // Torna binários baixados resolvíveis pelo binPath (síncrono).
  await ToolInstaller().registerBinDir();
  final localeProvider = LocaleProvider();
  await localeProvider.load();
  final themeProvider = ThemeProvider();
  await themeProvider.load();
  final profileProvider = ProfileProvider();
  await profileProvider.load();
  runApp(
    MultiProvider(
      providers: [
        ChangeNotifierProvider(create: (_) => ScanViewModel()),
        ChangeNotifierProvider.value(value: localeProvider),
        ChangeNotifierProvider.value(value: themeProvider),
        ChangeNotifierProvider.value(value: profileProvider),
      ],
      child: const MyApp(),
    ),
  );
}

const _seedColor = Colors.deepPurple;

ThemeData _buildTheme(Brightness brightness) => ThemeData(
  useMaterial3: true,
  colorScheme: ColorScheme.fromSeed(
    seedColor: _seedColor,
    brightness: brightness,
  ),
);

class MyApp extends StatelessWidget {
  const MyApp({super.key});

  @override
  Widget build(BuildContext context) {
    final locale = context.watch<LocaleProvider>().locale;
    final themeMode = context.watch<ThemeProvider>().mode;
    return MaterialApp(
      themeMode: themeMode,
      theme: _buildTheme(Brightness.light),
      darkTheme: _buildTheme(Brightness.dark),
      onGenerateTitle: (context) => AppLocalizations.of(context).appTitle,
      locale: locale,
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      supportedLocales: AppLocalizations.supportedLocales,
      home: const HomeScreen(),
    );
  }
}
