#include <jni.h>
#include <stdio.h>
typedef void *H;
extern H eglGetDisplay(H);
extern unsigned eglInitialize(H,int*,int*),eglBindAPI(unsigned),eglChooseConfig(H,const int*,H*,int,int*),eglMakeCurrent(H,H,H,H),eglTerminate(H),eglDestroyContext(H,H),eglDestroySurface(H,H),eglGetError(void);
extern H eglCreateContext(H,H,H,const int*),eglCreatePbufferSurface(H,H,const int*);
extern const unsigned char *glGetString(unsigned);
static H display,context,target;
JNIEXPORT jstring JNICALL Java_EglContext_start(JNIEnv *env,jclass cls){
 int n=0;
 H conf=0;
 const int cfg[]={0x3033,1,0x3040,8,0x3024,8,0x3023,8,0x3022,8,0x3021,8,0x3038};
 const int dims[]={0x3057,8,0x3056,8,0x3038};
 display=eglGetDisplay(0);
 if(!display||!eglInitialize(display,0,0)||!eglBindAPI(0x30a2)||!eglChooseConfig(display,cfg,&conf,1,&n)||!n
    ||!(target=eglCreatePbufferSurface(display,conf,dims))||!(context=eglCreateContext(display,conf,0,0))||!eglMakeCurrent(display,target,target,context)){
  fprintf(stderr,"EGL context error 0x%x\n",eglGetError());return NULL;
 }
 char driver[280];
 snprintf(driver,sizeof driver,"%s (%s)",glGetString(0x1f01),glGetString(0x1f02));
 return (*env)->NewStringUTF(env,driver);
}
JNIEXPORT void JNICALL Java_EglContext_stop(JNIEnv *env,jclass cls){
 eglMakeCurrent(display,0,0,0);eglDestroyContext(display,context);eglDestroySurface(display,target);eglTerminate(display);
}
extern void *eglGetProcAddress(const char *);
static void *lookup(void *unused,const char *name){return eglGetProcAddress(name);}
JNIEXPORT jlong JNICALL Java_EglContext_proc(JNIEnv *env,jclass cls){return (jlong)lookup;}
