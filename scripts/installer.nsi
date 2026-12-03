Unicode true
RequestExecutionLevel user
SetCompressor /SOLID lzma
Name "FinancePlus Indonesia"
OutFile "${OUTPUT}"
InstallDir "$LOCALAPPDATA\Programs\FinancePlus Indonesia"
InstallDirRegKey HKCU "Software\FinancePlus Indonesia" "InstallDir"

VIProductVersion "${VERSION}.0"
VIAddVersionKey "ProductName" "FinancePlus Indonesia"
VIAddVersionKey "FileDescription" "FinancePlus Indonesia Setup"
VIAddVersionKey "FileVersion" "${VERSION}"
VIAddVersionKey "LegalCopyright" "Adrian463588"

!include "MUI2.nsh"
!include "x64.nsh"
!include "WinVer.nsh"
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "English"

Function .onInit
  ${IfNot} ${RunningX64}
    MessageBox MB_ICONSTOP "FinancePlus membutuhkan Windows x64."
    Abort
  ${EndIf}
  ${IfNot} ${AtLeastWin10}
    MessageBox MB_ICONSTOP "FinancePlus membutuhkan Windows 10 atau 11."
    Abort
  ${EndIf}
FunctionEnd

Section "FinancePlus Indonesia"
  SetOutPath "$INSTDIR"
  File "${BUNDLE}\financeplus.exe"
  File "${BUNDLE}\PANDUAN.md"
  File "${BUNDLE}\THIRD-PARTY-NOTICES.txt"
  SetOutPath "$INSTDIR\models"
  File "${BUNDLE}\models\*.onnx"
  File "${BUNDLE}\models\LICENSE.md"
  SetOutPath "$INSTDIR\templates"
  File "${BUNDLE}\templates\*.xlsx"
  File "${BUNDLE}\templates\*.docx"
  File "${BUNDLE}\templates\*.pdf"
  File "${BUNDLE}\templates\README.md"
  SetOutPath "$INSTDIR"
  WriteUninstaller "$INSTDIR\Uninstall.exe"
  CreateDirectory "$SMPROGRAMS\FinancePlus Indonesia"
  CreateShortCut "$SMPROGRAMS\FinancePlus Indonesia\FinancePlus Indonesia.lnk" "$INSTDIR\financeplus.exe"
  CreateShortCut "$SMPROGRAMS\FinancePlus Indonesia\Mode Contoh.lnk" "$INSTDIR\financeplus.exe" "--demo"
  WriteRegStr HKCU "Software\FinancePlus Indonesia" "InstallDir" "$INSTDIR"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\FinancePlus Indonesia" "DisplayName" "FinancePlus Indonesia"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\FinancePlus Indonesia" "DisplayVersion" "${VERSION}"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\FinancePlus Indonesia" "Publisher" "Adrian463588"
  WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\FinancePlus Indonesia" "UninstallString" '"$INSTDIR\Uninstall.exe"'
SectionEnd

Section "Uninstall"
  Delete "$SMPROGRAMS\FinancePlus Indonesia\FinancePlus Indonesia.lnk"
  Delete "$SMPROGRAMS\FinancePlus Indonesia\Mode Contoh.lnk"
  RmDir "$SMPROGRAMS\FinancePlus Indonesia"
  Delete "$INSTDIR\templates\contoh-bukti.xlsx"
  Delete "$INSTDIR\templates\contoh-bukti.docx"
  Delete "$INSTDIR\templates\contoh-bukti.pdf"
  Delete "$INSTDIR\templates\README.md"
  RmDir "$INSTDIR\templates"
  Delete "$INSTDIR\models\text-detection.onnx"
  Delete "$INSTDIR\models\text-recognition.onnx"
  Delete "$INSTDIR\models\LICENSE.md"
  RmDir "$INSTDIR\models"
  Delete "$INSTDIR\PANDUAN.md"
  Delete "$INSTDIR\THIRD-PARTY-NOTICES.txt"
  Delete "$INSTDIR\financeplus.exe"
  Delete "$INSTDIR\Uninstall.exe"
  RmDir "$INSTDIR"
  DeleteRegKey HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\FinancePlus Indonesia"
  DeleteRegKey HKCU "Software\FinancePlus Indonesia"
SectionEnd
