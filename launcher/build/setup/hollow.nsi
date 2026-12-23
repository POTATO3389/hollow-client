; The installer for Windows. build/pack.mjs calls it with VERSION, STAGE (the finished folder), OUT and SIZE (KB).
Unicode true
SetCompressor /SOLID /FINAL lzma
SetCompressorDictSize 128
!include LogicLib.nsh
!include WinVer.nsh
!include x64.nsh

!define NAME "Hollow Client"
!define LIST "Software\Microsoft\Windows\CurrentVersion\Uninstall\HollowClient"

Name "${NAME}"
OutFile "${OUT}"
InstallDir "$LOCALAPPDATA\Programs\${NAME}"
RequestExecutionLevel user
ManifestDPIAware true
ManifestSupportedOS all
Icon "..\..\assets\icons\icon.ico"
UninstallIcon "..\..\assets\icons\icon.ico"
XPStyle on
AutoCloseWindow true
ShowInstDetails nevershow
ShowUninstDetails nevershow
BrandingText " "
Caption "${NAME}"
UninstallCaption "${NAME}"
SubCaption 3 " "
UninstallSubCaption 1 " "

VIProductVersion "${VERSION}.0"
VIAddVersionKey ProductName "${NAME}"
VIAddVersionKey FileDescription "${NAME} Setup"
VIAddVersionKey FileVersion "${VERSION}"
VIAddVersionKey ProductVersion "${VERSION}"
VIAddVersionKey LegalCopyright "MIT License"

Page instfiles "" dress
UninstPage instfiles "" un.dress

Var W
Var H
Var K
Var DPI

; One picture with a bar in it instead of the usual grey window.
!macro DRESS UN WHAT
Function ${UN}dress
	InitPluginsDir
	System::Call 'user32::GetDC(p0)p.r0'
	System::Call 'gdi32::GetDeviceCaps(pr0,i88)i.s'
	Pop $DPI
	System::Call 'user32::ReleaseDC(p0,pr0)'
	IntOp $W 600 * $DPI
	IntOp $W $W / 96
	IntOp $H 340 * $DPI
	IntOp $H $H / 96
	${If} $DPI <= 108
		File "/oname=$PLUGINSDIR\back.bmp" "${WHAT}-100.bmp"
	${ElseIf} $DPI <= 132
		File "/oname=$PLUGINSDIR\back.bmp" "${WHAT}-125.bmp"
	${ElseIf} $DPI <= 156
		File "/oname=$PLUGINSDIR\back.bmp" "${WHAT}-150.bmp"
	${Else}
		File "/oname=$PLUGINSDIR\back.bmp" "${WHAT}-200.bmp"
	${EndIf}
	; no frame, no buttons, in the middle of the screen
	System::Call 'user32::GetWindow(p$HWNDPARENT,i5)p.r1'
	${DoWhile} $1 P<> 0
		System::Call 'user32::GetWindow(pr1,i2)p.r2'
		ShowWindow $1 0
		StrCpy $1 $2
	${Loop}
	System::Call 'user32::GetSystemMetrics(i0)i.r3'
	System::Call 'user32::GetSystemMetrics(i1)i.r4'
	IntOp $3 $3 - $W
	IntOp $3 $3 / 2
	IntOp $4 $4 - $H
	IntOp $4 $4 / 2
	System::Call 'user32::SetWindowLong(p$HWNDPARENT,i-16,i0x82000000)'
	System::Call 'user32::SetWindowLong(p$HWNDPARENT,i-20,i0x00040000)'
	System::Call 'user32::SetWindowPos(p$HWNDPARENT,p0,ir3,ir4,i$W,i$H,i0x0060)'
	FindWindow $0 "#32770" "" $HWNDPARENT
	System::Call 'user32::SetWindowPos(pr0,p0,i0,i0,i$W,i$H,i0x0060)'
	SetCtlColors $0 0xD9CDF2 0x0C0716
	SetCtlColors $HWNDPARENT 0xD9CDF2 0x0C0716
	GetDlgItem $1 $0 1006
	ShowWindow $1 0
	GetDlgItem $1 $0 1027
	ShowWindow $1 0
	GetDlgItem $1 $0 1016
	ShowWindow $1 0
	GetDlgItem $1 $0 1031
	ShowWindow $1 0
	; the picture, behind everything else
	System::Call 'user32::CreateWindowEx(i0,t"STATIC",t"",i0x5400000E,i0,i0,i$W,i$H,pr0,p0,p0,p0)p.r2'
	System::Call 'user32::LoadImage(p0,t"$PLUGINSDIR\back.bmp",i0,i$W,i$H,i0x10)p.r5'
	SendMessage $2 0x172 0 $5
	System::Call 'user32::SetWindowPos(pr2,p1,i0,i0,i0,i0,i0x0013)'
	; the bar, in amethyst
	GetDlgItem $1 $0 1004
	System::Call 'uxtheme::SetWindowTheme(pr1,w" ",w" ")'
	System::Call 'user32::SetWindowLong(pr1,i-20,i0)'
	System::Call 'user32::SetWindowLong(pr1,i-16,i0x54000001)'
	SendMessage $1 0x409 0 0x00FF6BA5
	SendMessage $1 0x2001 0 0x00542038
	IntOp $3 38 * $DPI
	IntOp $3 $3 / 96
	IntOp $4 284 * $DPI
	IntOp $4 $4 / 96
	IntOp $5 524 * $DPI
	IntOp $5 $5 / 96
	IntOp $6 5 * $DPI
	IntOp $6 $6 / 96
	System::Call 'user32::SetWindowPos(pr1,p0,ir3,ir4,ir5,ir6,i0x0060)'
FunctionEnd
!macroend
!insertmacro DRESS "" "in"
!insertmacro DRESS "un." "out"

; Hollow has to be closed while its files are changed. It is asked nicely first; a game keeps running.
!macro QUIET
	nsExec::Exec '"$SYSDIR\taskkill.exe" /im "${NAME}.exe"'
	Pop $K
	${If} $K == 0
		Sleep 1800
		nsExec::Exec '"$SYSDIR\taskkill.exe" /f /im "${NAME}.exe"'
		Pop $K
		Sleep 400
	${EndIf}
!macroend

Function .onInit
	${IfNot} ${RunningX64}
	${OrIfNot} ${AtLeastWin10}
		MessageBox MB_OK|MB_ICONINFORMATION "${NAME} needs Windows 10 or 11 with 64 bits." /SD IDOK
		Abort
	${EndIf}
FunctionEnd

Section
	!insertmacro QUIET
	SetOutPath "$INSTDIR"
	RMDir /r "$INSTDIR\resources"
	ClearErrors
	File /r "${STAGE}\*"
	${If} ${Errors}
		MessageBox MB_OK|MB_ICONEXCLAMATION "Some files could not be written. Close ${NAME} and try again." /SD IDOK
		Abort
	${EndIf}
	WriteUninstaller "$INSTDIR\Uninstall.exe"
	CreateShortcut "$SMPROGRAMS\${NAME}.lnk" "$INSTDIR\${NAME}.exe"
	${IfNot} ${FileExists} "$INSTDIR\.keep"
		; only the first time: whoever has thrown the shortcut away does not want it back
		CreateShortcut "$DESKTOP\${NAME}.lnk" "$INSTDIR\${NAME}.exe"
		FileOpen $0 "$INSTDIR\.keep" w
		FileClose $0
	${EndIf}
	WriteRegStr HKCU "${LIST}" DisplayName "${NAME}"
	WriteRegStr HKCU "${LIST}" DisplayVersion "${VERSION}"
	WriteRegStr HKCU "${LIST}" DisplayIcon "$INSTDIR\${NAME}.exe"
	WriteRegStr HKCU "${LIST}" Publisher "Hollow Client"
	WriteRegStr HKCU "${LIST}" InstallLocation "$INSTDIR"
	WriteRegStr HKCU "${LIST}" UninstallString '"$INSTDIR\Uninstall.exe"'
	WriteRegStr HKCU "${LIST}" QuietUninstallString '"$INSTDIR\Uninstall.exe" /S'
	WriteRegDWORD HKCU "${LIST}" EstimatedSize ${SIZE}
	WriteRegDWORD HKCU "${LIST}" NoModify 1
	WriteRegDWORD HKCU "${LIST}" NoRepair 1
SectionEnd

Function .onInstSuccess
	${IfNot} ${Silent}
		Exec '"$INSTDIR\${NAME}.exe"'
	${EndIf}
FunctionEnd

; Takes away the program. Profiles and settings in %APPDATA%\Hollow stay: they hold links to the player's own worlds, and
; nothing here may ever follow one of those.
Section Uninstall
	!insertmacro QUIET
	Delete "$SMPROGRAMS\${NAME}.lnk"
	Delete "$DESKTOP\${NAME}.lnk"
	RMDir /r "$INSTDIR"
	DeleteRegKey HKCU "${LIST}"
SectionEnd
