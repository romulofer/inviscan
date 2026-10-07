import '../l10n/app_localizations.dart';
import 'header_validation.dart';

/// Mensagem localizada para um erro de validação de cabeçalho.
String headerErrorLabel(AppLocalizations l10n, HeaderError e) => switch (e) {
  HeaderError.emptyName => l10n.headerErrorEmptyName,
  HeaderError.invalidName => l10n.headerErrorInvalidName,
  HeaderError.forbiddenName => l10n.headerErrorForbidden,
  HeaderError.invalidValue => l10n.headerErrorInvalidValue,
  HeaderError.valueTooLong => l10n.headerErrorTooLong(kMaxHeaderValueLength),
  HeaderError.duplicate => l10n.headerErrorDuplicate,
};
