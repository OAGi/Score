package org.oagi.score.gateway.http.api.mail.controller.payload;

import org.oagi.score.gateway.http.api.bie_management.model.TopLevelAsbiepSummaryRecord;
import org.oagi.score.gateway.http.api.bie_management.model.bie_package.BiePackageSummaryRecord;
import org.oagi.score.gateway.http.api.cc_management.model.CcOwnershipSubject;

/**
 * What a request to transfer an ownership says of what is asked for. The server makes it once from what it knows of the
 * subject, and the mail and the message of the request each tell it in their own words. A field that does not belong to the type
 * (or has no value) is {@code null}.
 *
 * @param type                  what is asked for
 * @param name                  the name: the DEN of a BIE or a core component, the name of a BIE Package
 * @param path                  the path of its page in the web application, for example {@code /profile_bie/7}
 * @param library               the library of a BIE or a core component
 * @param release               the release of a BIE or a core component
 * @param propertyTerm          the property term of a BIE
 * @param versionId             the version ID of a BIE Package
 * @param versionName           the version name of a BIE Package
 * @param coreComponentType     the type of a core component: {@code ACC}, {@code ASCCP}, {@code BCCP} or {@code DT}
 */
public record OwnershipTransferRequestSubject(Type type, String name, String path, String library, String release,
                                              String propertyTerm, String versionId, String versionName,
                                              String coreComponentType) {

    public enum Type {
        BIE, BIE_PACKAGE, CORE_COMPONENT
    }

    public static OwnershipTransferRequestSubject ofBie(TopLevelAsbiepSummaryRecord bie) {
        return new OwnershipTransferRequestSubject(Type.BIE, bie.den(), "/profile_bie/" + bie.topLevelAsbiepId().value(),
                bie.library() == null ? null : bie.library().name(), bie.release() == null ? null : bie.release().releaseNum(),
                bie.propertyTerm(), null, null, null);
    }

    public static OwnershipTransferRequestSubject ofBiePackage(BiePackageSummaryRecord biePackage) {
        return new OwnershipTransferRequestSubject(Type.BIE_PACKAGE, biePackage.name(),
                "/bie_package/" + biePackage.biePackageId().value(), null, null, null,
                biePackage.versionId(), biePackage.versionName(), null);
    }

    public static OwnershipTransferRequestSubject ofCoreComponent(CcOwnershipSubject cc) {
        return new OwnershipTransferRequestSubject(Type.CORE_COMPONENT, cc.den(), cc.webPath(),
                cc.library() == null ? null : cc.library().name(), cc.release() == null ? null : cc.release().releaseNum(),
                null, null, null, cc.type());
    }
}
