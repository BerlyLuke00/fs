import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.InstrumentationParameters
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

/**
 * Fire OS 5 (Android 5.1, API 22): recent Compose ripple code calls RippleDrawable.getRadius()/setRadius(int),
 * which only exist from API 23 -> NoSuchMethodError as soon as a ripple is drawn (D-pad focus, clicks).
 * Rewrite those calls in androidx.compose.material.ripple to a static helper that falls back to the
 * hidden API 21/22 method on old devices and calls the real method on API 23+.
 */
abstract class RippleApi22Fix : AsmClassVisitorFactory<InstrumentationParameters.None> {
    override fun createClassVisitor(classContext: ClassContext, nextClassVisitor: ClassVisitor): ClassVisitor =
        object : ClassVisitor(Opcodes.ASM9, nextClassVisitor) {
            override fun visitMethod(
                access: Int, name: String?, descriptor: String?, signature: String?, exceptions: Array<out String>?
            ): MethodVisitor {
                val mv = super.visitMethod(access, name, descriptor, signature, exceptions)
                return object : MethodVisitor(Opcodes.ASM9, mv) {
                    override fun visitMethodInsn(opcode: Int, owner: String, mName: String, mDesc: String, itf: Boolean) {
                        val rippleOwner = owner == "android/graphics/drawable/RippleDrawable" ||
                            owner.startsWith("androidx/compose/material/ripple/")
                        if (opcode == Opcodes.INVOKEVIRTUAL && rippleOwner &&
                            ((mName == "getRadius" && mDesc == "()I") || (mName == "setRadius" && mDesc == "(I)V"))
                        ) {
                            val desc = if (mName == "getRadius") "(Landroid/graphics/drawable/RippleDrawable;)I"
                                else "(Landroid/graphics/drawable/RippleDrawable;I)V"
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "io/github/jqssun/airplay/compat/RippleCompat", mName, desc, false)
                        } else {
                            super.visitMethodInsn(opcode, owner, mName, mDesc, itf)
                        }
                    }
                }
            }
        }

    override fun isInstrumentable(classData: ClassData): Boolean =
        classData.className.startsWith("androidx.compose.material.ripple.")
}
