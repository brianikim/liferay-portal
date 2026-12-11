/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.digital.sales.room.web.internal.util;

import com.liferay.account.exception.NoSuchEntryException;
import com.liferay.account.service.AccountEntryLocalServiceUtil;
import com.liferay.account.service.AccountEntryUserRelLocalServiceUtil;
import com.liferay.digital.sales.room.constants.DSRTicketConstants;
import com.liferay.petra.string.StringBundler;
import com.liferay.portal.kernel.exception.NoSuchRoleException;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.exception.RoleAssignmentException;
import com.liferay.portal.kernel.json.JSONFactoryUtil;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Role;
import com.liferay.portal.kernel.model.Ticket;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.model.role.RoleConstants;
import com.liferay.portal.kernel.service.RoleLocalServiceUtil;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.service.TicketLocalServiceUtil;
import com.liferay.portal.kernel.service.UserGroupRoleLocalServiceUtil;
import com.liferay.portal.kernel.service.UserLocalServiceUtil;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.liveusers.LiveUsers;

import java.util.Date;

/**
 * @author Brian I. Kim
 */
public class InviteMemberUtil {

	public static void addMember(Ticket ticket, User user)
		throws PortalException {

		JSONObject jsonObject = JSONFactoryUtil.createJSONObject(
			ticket.getExtraInfo());

		long accountEntryId = jsonObject.getLong("accountEntryId");

		if ((accountEntryId > 0) &&
			(AccountEntryLocalServiceUtil.fetchAccountEntry(accountEntryId) ==
				null)) {

			throw new NoSuchEntryException(
				"No account entry exists with the primary key " +
					accountEntryId);
		}

		Role role = null;

		String roleKey = jsonObject.getString("roleKey");

		if (Validator.isNotNull(roleKey)) {
			role = RoleLocalServiceUtil.fetchRole(user.getCompanyId(), roleKey);

			if (role == null) {
				throw new NoSuchRoleException(
					"No role exists with the key " + roleKey);
			}

			if (role.getType() != RoleConstants.TYPE_SITE) {
				throw new RoleAssignmentException(
					StringBundler.concat(
						"Role type ",
						RoleConstants.getTypeLabel(role.getType()), " is not ",
						RoleConstants.getTypeLabel(RoleConstants.TYPE_SITE)));
			}
		}

		long groupId = ticket.getClassPK();

		UserLocalServiceUtil.addGroupUser(groupId, user.getUserId());

		if (accountEntryId > 0) {
			AccountEntryUserRelLocalServiceUtil.addAccountEntryUserRel(
				accountEntryId, user.getUserId());
		}

		if (role != null) {
			UserGroupRoleLocalServiceUtil.addUserGroupRoles(
				user.getUserId(), groupId, new long[] {role.getRoleId()});
		}

		LiveUsers.joinGroup(user.getCompanyId(), groupId, user.getUserId());

		if (!jsonObject.isNull("membershipExpirationDate")) {
			TicketLocalServiceUtil.addTicket(
				user.getCompanyId(), Group.class.getName(), groupId,
				DSRTicketConstants.TYPE_EXPIRE_MEMBERSHIP, null,
				JSONUtil.put(
					"userId", user.getUserId()
				).toString(),
				new Date(jsonObject.getLong("membershipExpirationDate")),
				new ServiceContext());
		}

		TicketLocalServiceUtil.deleteTicket(ticket);
	}

}