package io.vc9.palmrelay

import java.security.MessageDigest
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.io.File
import java.util.regex.Pattern
import org.junit.Before
import org.junit.Test

// Only the dedicated AVD used for QA, which has the official Fake Wallet installed.
// Run with the arguments in the README. No real wallet should be installed on the AVD.
class CounterTest {
    private val inst=InstrumentationRegistry.getInstrumentation()
    private val ctx=inst.targetContext
    private val app="io.vc9.palmrelay"
    private val wallet="com.solana.mobilewalletadapter.fakewallet"
    private val device=UiDevice.getInstance(inst)
    private val dir=File(ctx.getExternalFilesDir(null),"counter")
    private val args=InstrumentationRegistry.getArguments()

    @Before fun prepare() {
        require(Build.HARDWARE.startsWith("ranchu") && ctx.packageName=="io.vc9.palmrelay.driver")
        require(args.getString("isolated")=="PalmQa33")
        val apk = ctx.packageManager.getApplicationInfo(wallet, 0).sourceDir
        val digest = MessageDigest.getInstance("SHA-256").digest(File(apk).readBytes())
        require(digest.joinToString("") { "%02x".format(it) } ==
            "fef985bb36a33b1952504b6be3c7c8b16acc61deeed6dcd151f9d72f5685d150")
        dir.mkdirs()
        device.wakeUp()
        device.executeShellCommand("am start -S -W -n $app/.MainActivity")
    }

    private fun pause(ms:Long=380) = Thread.sleep(ms)
    private fun capture(tag:String) {
        pause()
        if(device.currentPackageName in setOf(app,wallet)){
            device.takeScreenshot(File(dir,"$tag.png"))
            device.dumpWindowHierarchy(File(dir,"$tag.xml"))
            if (args.getString("demo") == "1") pause(2500)
        }
    }
    private fun find(pattern:String, pkg:String=app, wait:Long=14000): androidx.test.uiautomator.UiObject2 {
        val node=device.wait(Until.findObject(By.pkg(pkg).text(Pattern.compile(pattern,Pattern.CASE_INSENSITIVE))),wait)
        if(node==null || device.currentPackageName!=pkg) {
            capture("unexpected")
            error("Expected $pattern in $pkg, found " + device.currentPackageName)
        }
        return node
    }
    private fun tap(pattern:String, pkg:String=app) {
        find(pattern,pkg).click()
        pause(275)
    }

    @Test fun oldPhoto() {
        find("Market print")
        tap("Check")
        tap("Open camera")
        find("Signature verified",wait=24000)
        find("Quote expired")
        capture("11-expired")
    }

    @Test fun forget() {
        find("Market print")
        pause(1600)
        if(device.hasObject(By.pkg(app).text(Pattern.compile(".*Forget")))) tap(".*Forget")
        find("Connect wallet")
    }

    @Test fun decline() {
        find("Market print")
        tap("3")
        find(".*[0-9] SOL",wait=17000)
        tap("Review quote")
        tap("Sign quote")
        tap("Decline",wallet)
        find("Request declined")
        capture("12-refused")
        tap("Close")
        find("Wallet request stopped.*")
        capture("12-declined")
        check(!device.hasObject(By.pkg(app).text("Face the buyer")))
    }

    @Test fun quote() {
        find("Market print")
        pause(2000)
        capture("01-counter")
        tap("HKD")
        tap("SKR")
        tap("8")
        tap("8")
        find(".*[0-9] SKR",wait=18000)
        pause(500)
        capture("02-price")
        if(device.hasObject(By.pkg(app).text("Connect wallet"))) {
            tap("Connect wallet")
            find("Authorize",wallet)
            pause(1700)
            capture("03-connect")
            tap("Authorize",wallet)
        }
        find("Review quote")
        pause(500)
        capture("04-connected")
        tap("Review quote")
        find("Sign quote")
        capture("05-review")
        tap("Sign quote")
        find("Authorize",wallet)
        capture("06-wallet")
        tap("Authorize",wallet)
        find("Face the buyer")
        capture("07-signed")
        tap("Face the buyer")
        capture("08-facing")
        tap("Turn back")
        tap("Check on this phone")
        find("Signature verified")
        find("Within 1% of market",wait=20000)
        capture("09-checked")
        tap("Check another code")
        find("Open QR image")
        capture("10-check")
    }
}
