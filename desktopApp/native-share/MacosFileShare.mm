/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

#import <AppKit/AppKit.h>
#include <jni.h>

@interface ZhihuFileShare : NSObject <NSSharingServicePickerDelegate>
@property(nonatomic, strong) NSSharingServicePicker *picker;
@end

// AppKit 的 delegate 是弱引用；只在系统选择面板存在期间保留它。
static ZhihuFileShare *activeSharing;

@implementation ZhihuFileShare
- (void)sharingServicePicker:(NSSharingServicePicker *)picker didChooseSharingService:(NSSharingService *)service {
    dispatch_async(dispatch_get_main_queue(), ^{
        if (activeSharing == self) activeSharing = nil;
        self.picker.delegate = nil;
        self.picker = nil;
    });
}
@end

static NSString *fromJava(JNIEnv *env, jstring value) {
    if (!value) return nil;
    const jchar *characters = env->GetStringChars(value, nullptr);
    if (!characters) return nil;
    NSString *result = [[NSString alloc] initWithCharacters:reinterpret_cast<const unichar *>(characters)
                                                    length:env->GetStringLength(value)];
    env->ReleaseStringChars(value, characters);
    return result;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_github_zly2006_zhihu_desktop_DesktopFileShareBridge_shareFile(
    JNIEnv *env, jobject, jobject, jstring path, jstring, jobject cancelled) {
    @autoreleasepool {
        jclass flagClass = env->GetObjectClass(cancelled);
        if (!flagClass) return JNI_FALSE;
        jmethodID getCancelled = env->GetMethodID(flagClass, "get", "()Z");
        env->DeleteLocalRef(flagClass);
        if (!getCancelled || env->CallBooleanMethod(cancelled, getCancelled) == JNI_TRUE || env->ExceptionCheck()) return JNI_FALSE;
        NSString *filePath = fromJava(env, path);
        if (env->ExceptionCheck()) return JNI_FALSE;
        __block NSString *failure = nil;
        __block BOOL offered = NO;
        void (^show)(void) = ^{
            @try {
                if (activeSharing) {
                    failure = @"Close the current sharing panel and try again.";
                    return;
                }
                NSWindow *window = NSApp.keyWindow ?: NSApp.mainWindow;
                NSView *view = window.contentView;
                BOOL isDirectory = NO;
                if (!view || !window.visible || !filePath.isAbsolutePath ||
                    ![NSFileManager.defaultManager fileExistsAtPath:filePath isDirectory:&isDirectory] || isDirectory) {
                    failure = @"The image file or application window is unavailable.";
                    return;
                }
                NSURL *file = [NSURL fileURLWithPath:filePath isDirectory:NO];
                activeSharing = [ZhihuFileShare new];
                activeSharing.picker = [[NSSharingServicePicker alloc] initWithItems:@[file]];
                activeSharing.picker.delegate = activeSharing;
                [activeSharing.picker showRelativeToRect:NSMakeRect(NSMidX(view.bounds), NSMidY(view.bounds), 1, 1)
                                                 ofView:view preferredEdge:NSMinYEdge];
                offered = YES;
            } @catch (NSException *exception) {
                activeSharing = nil;
                failure = exception.reason ?: @"System file sharing failed.";
            }
        };
        if (NSThread.isMainThread) show();
        else dispatch_sync(dispatch_get_main_queue(), show);
        if (failure) {
            env->ThrowNew(env->FindClass("java/io/IOException"), failure.UTF8String);
            return JNI_FALSE;
        }
        // Picker 持有文件 NSURL；不声称用户选择了服务或完成发送。
        return offered ? JNI_TRUE : JNI_FALSE;
    }
}
