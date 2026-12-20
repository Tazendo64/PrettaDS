#pragma once
#ifdef _WIN32
  #define WIN32_LEAN_AND_MEAN
  #define NOMINMAX
  #include <winsock2.h>
  #include <ws2tcpip.h>
  #include <windows.h>
  #include <io.h>
  #pragma comment(lib, "ws2_32.lib")
  typedef int socklen_t;
  typedef SSIZE_T ssize_t;
  inline void CloseSocketCompat(SOCKET s) { closesocket(s); }
  inline void* DynOpen(const char* p) { return (void*)LoadLibraryA(p); }
  inline void* DynSym(void* h, const char* s) { return (void*)GetProcAddress((HMODULE)h, s); }
  inline void DynClose(void* h) { if (h) FreeLibrary((HMODULE)h); }
  inline const char* DynErr() { return "Win32 DLL Load Error"; }
  struct WinSockAutoInit {
      WinSockAutoInit() { WSADATA w; WSAStartup(MAKEWORD(2,2), &w); }
  };
  static WinSockAutoInit g_wsaInit;
#else
  #include <sys/socket.h>
  #include <netinet/in.h>
  #include <arpa/inet.h>
  #include <netdb.h>
  #include <unistd.h>
  #include <dlfcn.h>
  inline void CloseSocketCompat(int s) { close(s); }
  inline void* DynOpen(const char* p) { return dlopen(p, RTLD_LAZY); }
  inline void* DynSym(void* h, const char* s) { return dlsym(h, s); }
  inline void DynClose(void* h) { if (h) dlclose(h); }
  inline const char* DynErr() { const char* e = dlerror(); return e ? e : "dlopen error"; }
#endif
